package pk.billubhai;

import jakarta.servlet.http.HttpSession;
import jakarta.transaction.Transactional;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.io.InputStream;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api")
public class StoreController {
 private final ShopRepo shops; private final ProductRepo products; private final SettingsRepo settings;
 private final AccountRepo accounts; private final OrderRepo orders;
 private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
 /** Original owner. Recovery account if a transferred Jagah 1 is removed/deactivated. */
 private static final String OWNER = "azharkhanbuai242@gmail.com";
 private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
 private static final Set<String> ORDER_STATUSES = Set.of("New","Confirmed","Shipped","Delivered","Cancelled");

 StoreController(ShopRepo s, ProductRepo p, SettingsRepo st, AccountRepo a, OrderRepo o) {
  shops = s; products = p; settings = st; accounts = a; orders = o;
 }

 // ---------- setup / migration ----------
 @ModelAttribute
 void init() {
  if (settings.findById(1L).isEmpty()) settings.save(new StoreSettings());
  StoreSettings st = settings.findById(1L).orElseGet(() -> settings.save(new StoreSettings()));
  boolean freshShops = shops.count() == 0;
  if (freshShops) for (int i = 1; i <= 10; i++) {
   Shop x = new Shop(); x.name = "Dukaan " + i;
   x.colour = List.of("#dbeafe","#dcfce7","#fce7f3","#fef3c7").get((i - 1) % 4);
   x.sortOrder = i + 3; shops.save(x);   // category shops take tartib 1-3 on a fresh store
  }
  // Category tabs are their own shops: Free Fire Tools, Trades, Brazil Sensi.
  // Seeded once (flag in settings) so owner renames/deletes are never undone;
  // an existing shop with that name is adopted instead of duplicated.
  if (!st.categoryShopsSeeded) {
   String[][] categoryShops = {
    {"free-fire-tools", "Free Fire Tools", "#fee2e2"},
    {"trades", "Trades", "#e0e7ff"},
    {"brazil-sensi", "Brazil Sensi", "#dcfce7"}};
   int nextSort = freshShops ? 1
    : shops.findAll().stream().mapToInt(x -> x.sortOrder).max().orElse(0) + 1;
   for (String[] c : categoryShops) {
    Optional<Shop> existing = shops.findAll().stream()
     .filter(x -> c[0].equals(x.categoryKey) || c[1].equalsIgnoreCase(x.name)
      || ("brazil-sensi".equals(c[0]) && "Brazil Sensei".equalsIgnoreCase(x.name)))
     .findFirst();
    if (existing.isPresent()) {
     Shop x = existing.get(); x.categoryKey = c[0]; shops.save(x);
    } else {
     Shop x = new Shop(); x.name = c[1]; x.colour = c[2];
     x.categoryKey = c[0]; x.sortOrder = nextSort++; x.visible = true;
     shops.save(x);
    }
   }
   st.categoryShopsSeeded = true; settings.save(st);
  }
  // Original owner account. Gmail and initial PIN are AZHAR's own, kept exactly as supplied.
  Optional<Account> original = accounts.findByEmailIgnoreCase(OWNER);
  if (original.isEmpty()) {
   String pin = System.getenv("OWNER_PIN");
   if (pin == null || pin.isBlank()) throw new IllegalStateException("OWNER_PIN environment variable set karein");
   Account a = new Account(); a.email = OWNER; a.pinHash = encoder.encode(pin);
   a.role = "OWNER"; a.jagah = 1; a.active = true; accounts.save(a);
  }
  // Migrate pre-existing rows from older builds: give maliks their ranked slots.
  List<Account> all = accounts.findAll();
  boolean hasJagah1 = all.stream().anyMatch(a -> a.active && a.jagah == 1 && isMalikRole(a));
  if (!hasJagah1) {
   accounts.findByEmailIgnoreCase(OWNER).ifPresent(a -> {
    a.role = "OWNER"; a.jagah = 1; a.active = true; accounts.save(a);
   });
   all = accounts.findAll();
  }
  Set<Integer> used = new HashSet<>();
  for (Account a : all) if (a.active && isMalikRole(a) && a.jagah >= 1 && a.jagah <= 3) used.add(a.jagah);
  for (Account a : all) {
   if (!isMalikRole(a) || !a.active) continue;
   if (a.jagah >= 1 && a.jagah <= 3) continue;
   int free = 0;
   for (int j = 2; j <= 3; j++) if (!used.contains(j)) { free = j; break; }
   if (free == 0) { a.active = false; a.jagah = 0; }        // never more than 3 malik slots
   else { a.jagah = free; a.role = "MALIK"; used.add(free); }
   accounts.save(a);
  }
 }

 // ---------- auth helpers ----------
 private boolean isMalikRole(Account a) { return "OWNER".equals(a.role) || "MALIK".equals(a.role); }
 /** Fresh copy from DB so deactivation / transfer takes effect on live sessions immediately. */
 private Account user(HttpSession s) {
  Object o = s.getAttribute("account");
  if (!(o instanceof Account)) return null;
  return accounts.findById(((Account) o).id).orElse(null);
 }
 /** Full control panel: any active malik, Jagah 1, 2 or 3. */
 private Account panel(HttpSession s) {
  Account a = user(s);
  if (a == null || !a.active || !isMalikRole(a) || a.jagah < 1 || a.jagah > 3)
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Control panel access required");
  return a;
 }
 /** Malik management: Jagah 1 only. Jagah 2/3 can never add/change/remove a malik. */
 private Account jagah1(HttpSession s) {
  Account a = panel(s);
  if (a.jagah != 1)
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sirf Jagah 1 wala malik malikon ko add/change/remove kar sakta hai");
  return a;
 }
 private void shopkeeper(HttpSession s) {
  Account a = user(s);
  if (a == null || !a.active || !"SHOPKEEPER".equals(a.role))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Shopkeeper access required");
 }
 private Shop ownShop(HttpSession s) {
  shopkeeper(s);
  try { return shops.findById(Long.valueOf(user(s).shopId)).orElseThrow(); }
  catch (Exception e) { throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Aapki dukaan nahi mili"); }
 }
 private String cleanEmail(Object raw) {
  String email = String.valueOf(raw == null ? "" : raw).trim().toLowerCase();
  if (!EMAIL.matcher(email).matches())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sahi Gmail likhein");
  return email;
 }
 private String cleanPin(Object raw) {
  String pin = String.valueOf(raw == null ? "" : raw).trim();
  if (pin.length() < 4)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password kam az kam 4 harf ka ho");
  return pin;
 }
 private void requireNewEmail(String email) {
  if (accounts.findByEmailIgnoreCase(email).isPresent())
   throw new ResponseStatusException(HttpStatus.CONFLICT, "Ye Gmail pehle se istemal mein hai");
 }
 private Map<String,Object> accountView(Account a) {
  return Map.of("id", a.id, "email", a.email, "role", a.role,
   "jagah", a.jagah, "shopId", a.shopId == null ? "" : a.shopId, "active", a.active);
 }
 /** If no active Jagah 1 remains, the original owner regains control (recovery). */
 private void recoverOriginalIfNeeded() {
  boolean hasJagah1 = accounts.findAll().stream().anyMatch(a -> a.active && a.jagah == 1 && isMalikRole(a));
  if (!hasJagah1) accounts.findByEmailIgnoreCase(OWNER).ifPresent(a -> {
   a.role = "OWNER"; a.jagah = 1; a.active = true; accounts.save(a);
  });
 }

 // ---------- public storefront ----------
 @GetMapping("/public") Map<String,Object> publicData() {
  StoreSettings st = settings.findById(1L).orElse(new StoreSettings());
  return Map.of(
   "settings", Map.of("storeName", st.storeName, "whatsapp", st.whatsapp,
    "deliveryCharges", st.deliveryCharges, "ordersEnabled", st.ordersEnabled,
    "shopkeeperLoginVisible", st.shopkeeperLoginVisible,
    "logoPhoto", st.logoPhoto == null ? "" : st.logoPhoto,
    "heroPhoto", st.heroPhoto == null ? "" : st.heroPhoto,
    "heroTitle", st.heroTitle == null ? "" : st.heroTitle,
    "heroText", st.heroText == null ? "" : st.heroText,
    "footerText", st.footerText == null ? "" : st.footerText),
   "shops", shops.findAll().stream().filter(x -> x.visible)
    .sorted(Comparator.comparingInt(x -> x.sortOrder)).toList(),
   "products", products.findAll().stream().filter(x -> x.shop != null && x.shop.visible).toList());
 }

 // ---------- login ----------
 @GetMapping("/setup-status") Map<String,Object> setupStatus() {
  return Map.of("setupRequired", false);
 }
 @PostMapping("/login") Map<String,Object> login(@RequestBody Map<String,String> b, HttpSession s) {
  String email = b.getOrDefault("email", "").trim().toLowerCase(), pin = b.getOrDefault("pin", "");
  String kind = b.getOrDefault("kind", "");
  Account a = accounts.findByEmailIgnoreCase(email)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Gmail ya password ghalat hai"));
  if (!a.active || (a.lockedUntil != null && a.lockedUntil.isAfter(Instant.now())))
   throw new ResponseStatusException(HttpStatus.LOCKED, "Account filhal locked hai, thodi dair baad try karein");
  if (!encoder.matches(pin, a.pinHash)) {
   a.failedAttempts++;
   if (a.failedAttempts >= 5) { a.lockedUntil = Instant.now().plusSeconds(900); a.failedAttempts = 0; }
   accounts.save(a);
   throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Gmail ya password ghalat hai");
  }
  if ("MALIK".equals(kind) && !isMalikRole(a))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Yeh Malik account nahi hai");
  if ("SHOPKEEPER".equals(kind) && !"SHOPKEEPER".equals(a.role))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Yeh Shopkeeper account nahi hai");
  String wantShop = b.getOrDefault("shopId", "");
  if ("SHOPKEEPER".equals(kind) && !wantShop.isBlank()
      && !wantShop.equals(a.shopId == null ? "" : a.shopId))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,
    "Ye Gmail is dukaan ki nahi hai. Apni dukaan select karein.");
  a.failedAttempts = 0; a.lockedUntil = null; accounts.save(a);
  s.setAttribute("account", a);
  return Map.of("role", a.role, "email", a.email, "jagah", a.jagah);
 }
 @PostMapping("/logout") void logout(HttpSession s) { s.invalidate(); }
 @GetMapping("/me") Map<String,Object> me(HttpSession s) {
  Account a = user(s);
  return (a == null || !a.active) ? Map.of("role", "GUEST")
   : Map.of("role", a.role, "email", a.email, "jagah", a.jagah,
     "shopId", a.shopId == null ? "" : a.shopId);
 }
 @PostMapping("/change-pin") Map<String,String> changePin(@RequestBody Map<String,String> b, HttpSession s) {
  Account a = user(s);
  if (a == null || !a.active) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Pehle login karein");
  if (!encoder.matches(b.getOrDefault("currentPin", ""), a.pinHash))
   throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Purana password ghalat hai");
  a.pinHash = encoder.encode(cleanPin(b.get("newPin")));
  a.mustChangePin = false; accounts.save(a);
  return Map.of("message", "Password change ho gaya");
 }

 // ---------- owner / malik control panel ----------
 @GetMapping("/owner") Map<String,Object> ownerData(HttpSession s) {
  Account me = panel(s);
  return Map.of("me", accountView(me),
   "settings", settings.findById(1L).orElseThrow(),
   "shops", shops.findAll().stream().sorted(Comparator.comparingInt(x -> x.sortOrder)).toList(),
   "products", products.findAll(),
   "orders", orders.findAll(),
   "accounts", accounts.findAll().stream().map(this::accountView).toList());
 }
 @PutMapping("/settings") StoreSettings saveSettings(@RequestBody StoreSettings incoming, HttpSession s) {
  panel(s);
  String delivery = incoming.deliveryCharges == null ? "0" : incoming.deliveryCharges.trim();
  if (!delivery.matches("\\d{1,9}"))
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Delivery charges sirf number mein likhein, maslan 200");
  if (incoming.storeName == null || incoming.storeName.isBlank())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Store name likhein");
  StoreSettings st = settings.findById(1L).orElse(new StoreSettings());
  st.storeName = incoming.storeName.trim();
  st.whatsapp = incoming.whatsapp == null ? "" : incoming.whatsapp.trim();
  st.deliveryCharges = delivery;
  st.ordersEnabled = incoming.ordersEnabled;
  st.shopkeeperLoginVisible = incoming.shopkeeperLoginVisible;
  st.logoPhoto = incoming.logoPhoto == null ? "" : incoming.logoPhoto.trim();
  st.heroPhoto = incoming.heroPhoto == null ? "" : incoming.heroPhoto.trim();
  st.heroTitle = incoming.heroTitle == null ? "" : incoming.heroTitle.trim();
  st.heroText = incoming.heroText == null ? "" : incoming.heroText.trim();
  st.footerText = incoming.footerText == null ? "" : incoming.footerText.trim();
  return settings.save(st);
 }
 @PostMapping("/shops") Shop addShop(@RequestBody Shop x, HttpSession s) {
  panel(s); x.id = null;
  if (x.name == null || x.name.isBlank())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan ka naam likhein");
  if (x.sortOrder <= 0) x.sortOrder = (int) shops.count() + 1;
  return shops.save(x);
 }
 @PutMapping("/shops/{id}") Shop editShop(@PathVariable Long id, @RequestBody Shop x, HttpSession s) {
  panel(s);
  Shop a = shops.findById(id)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dukaan nahi mili"));
  if (x.name == null || x.name.isBlank())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan ka naam likhein");
  a.name = x.name; a.colour = x.colour; a.shopkeeperName = x.shopkeeperName;
  a.whatsapp = x.whatsapp; a.visible = x.visible; a.photo = x.photo;
  if (x.sortOrder > 0) a.sortOrder = x.sortOrder;   // never overwrite tartib with the id
  return shops.save(a);
 }
 @DeleteMapping("/shops/{id}") void deleteShop(@PathVariable Long id, HttpSession s) {
  panel(s);
  if (!shops.existsById(id))
   throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Dukaan nahi mili");
  boolean hasProducts = products.findAll().stream().anyMatch(p -> p.shop != null && id.equals(p.shop.id));
  if (hasProducts)
   throw new ResponseStatusException(HttpStatus.CONFLICT,
    "Is dukaan mein products hain. Pehle products delete ya doosri dukaan mein move karein, phir dukaan delete karein.");
  boolean hasKeeper = accounts.findByShopId(String.valueOf(id)).stream().anyMatch(a -> a.active);
  if (hasKeeper)
   throw new ResponseStatusException(HttpStatus.CONFLICT,
    "Is dukaan ka shopkeeper account hai. Pehle woh account band karein, phir dukaan delete karein.");
  shops.deleteById(id);
 }
 private void validateProduct(Product x) {
  if (x.name == null || x.name.isBlank())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product ka naam likhein");
  if (x.price <= 0)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Price sahi likhein");
  if (x.stock < 0)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock sahi likhein");
  if (x.discount < 0 || x.discount > 90)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Discount 0 se 90 ke darmiyan ho");
 }
 @PostMapping("/products") Product addProduct(@RequestBody Product x, HttpSession s) {
  Account a = user(s);
  if (a == null || !a.active) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Pehle login karein");
  validateProduct(x);
  x.id = null;
  if ("SHOPKEEPER".equals(a.role)) { x.shop = ownShop(s);
   if (x.whatsapp == null || x.whatsapp.isBlank()) x.whatsapp = x.shop.whatsapp;
   return products.save(x); }
  panel(s);
  if (x.shop == null || x.shop.id == null)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan select karein");
  x.shop = shops.findById(x.shop.id)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan nahi mili"));
  return products.save(x);
 }
 @PutMapping("/products/{id}") Product editProduct(@PathVariable Long id, @RequestBody Product x, HttpSession s) {
  panel(s); validateProduct(x);
  Product p = products.findById(id)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product nahi mila"));
  p.name = x.name; p.description = x.description; p.price = x.price; p.discount = x.discount;
  p.stock = x.stock; p.category = x.category; p.photo = x.photo; p.whatsapp = x.whatsapp;
  if (x.shop != null && x.shop.id != null)
   p.shop = shops.findById(x.shop.id)
    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan nahi mili"));
  return products.save(p);
 }
 @DeleteMapping("/products/{id}") void deleteProduct(@PathVariable Long id, HttpSession s) {
  panel(s);
  if (!products.existsById(id))
   throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product nahi mila");
  products.deleteById(id);
 }
 @PostMapping("/upload") Map<String,String> upload(@RequestParam MultipartFile photo, HttpSession s) {
  Account a = user(s);
  if (a == null || !a.active || (!isMalikRole(a) && !"SHOPKEEPER".equals(a.role)))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Login required");
  if (photo == null || photo.isEmpty())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo select karein");
  String ext = imageExtension(photo);   // images only, checked by content type AND file signature
  try {
   String name = UUID.randomUUID() + ext;
   Path dir = Paths.get("uploads"); Files.createDirectories(dir);
   try (InputStream in = photo.getInputStream()) {
    Files.copy(in, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
   }
   return Map.of("url", "/uploads/" + name);
  } catch (ResponseStatusException e) { throw e; }
  catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo upload nahi hui"); }
 }
 private String imageExtension(MultipartFile photo) {
  String type = photo.getContentType() == null ? "" : photo.getContentType().toLowerCase();
  Map<String,String> allowed = Map.of(
   "image/jpeg", ".jpg", "image/png", ".png", "image/webp", ".webp", "image/gif", ".gif");
  String ext = allowed.get(type);
  if (ext == null)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sirf photo (JPG, PNG, WEBP, GIF) upload karein");
  try (InputStream in = photo.getInputStream()) {
   byte[] h = in.readNBytes(12);
   boolean ok = switch (ext) {
    case ".jpg" -> h.length > 2 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8;
    case ".png" -> h.length > 3 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
    case ".gif" -> h.length > 3 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F';
    case ".webp" -> h.length > 11 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                     && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
    default -> false;
   };
   if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ye file asal photo nahi lagti");
  } catch (ResponseStatusException e) { throw e; }
  catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo parhi nahi gayi"); }
  return ext;
 }

 // ---------- orders ----------
 @PostMapping("/orders") @Transactional PurchaseOrder placeOrder(@RequestBody Map<String,Object> b) {
  StoreSettings st = settings.findById(1L).orElseThrow();
  if (!st.ordersEnabled)
   throw new ResponseStatusException(HttpStatus.CONFLICT, "Orders filhal band hain");
  String name = str(b.get("name")), phone = str(b.get("phone")), address = str(b.get("address"));
  if (name.isBlank() || phone.isBlank() || address.isBlank())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Naam, phone aur address complete karein");
  Object rawItems = b.get("items");
  if (!(rawItems instanceof List<?> list) || list.isEmpty())
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart khaali hai, pehle product add karein");
  // Merge duplicate lines so stock is checked on the full quantity.
  Map<Long,Integer> wanted = new LinkedHashMap<>();
  for (Object o : list) {
   if (!(o instanceof Map<?,?> item))
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart sahi nahi hai");
   long id; int qty;
   try {
    id = Long.parseLong(String.valueOf(item.get("id")));
    qty = Integer.parseInt(String.valueOf(item.get("qty")));
   } catch (Exception e) {
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart sahi nahi hai");
   }
   if (qty < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity sahi likhein");
   wanted.merge(id, qty, Integer::sum);
  }
  long total = 0;
  List<String> lines = new ArrayList<>();
  for (Map.Entry<Long,Integer> e : wanted.entrySet()) {
   Product p = products.findById(e.getKey())
    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ek product ab available nahi hai"));
   if (p.stock < e.getValue())
    throw new ResponseStatusException(HttpStatus.CONFLICT, p.name + " ka stock available nahi hai");
   p.stock -= e.getValue(); products.save(p);
   total += p.price * (100 - p.discount) / 100 * e.getValue();
   lines.add(p.name + " x" + e.getValue());
  }
  PurchaseOrder o = new PurchaseOrder();
  o.customerName = name; o.phone = phone; o.address = address;
  o.itemsJson = String.join(", ", lines);
  o.total = total;
  o.delivery = parseDelivery(st.deliveryCharges);
  return orders.save(o);
 }
 private String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }
 private long parseDelivery(String v) {
  try { return Math.max(0, Long.parseLong(v == null ? "0" : v.trim())); }
  catch (Exception e) { return 0; }   // bad settings text must never crash an order
 }
 @GetMapping("/orders") List<PurchaseOrder> orderList(HttpSession s) { panel(s); return orders.findAll(); }
 @PutMapping("/orders/{id}") PurchaseOrder updateOrder(@PathVariable Long id,
   @RequestBody Map<String,String> b, HttpSession s) {
  panel(s);
  String status = b.getOrDefault("status", "");
  if (!ORDER_STATUSES.contains(status))
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order status sahi select karein");
  PurchaseOrder o = orders.findById(id)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order nahi mila"));
  o.status = status; return orders.save(o);
 }

 // ---------- shopkeepers ----------
 @GetMapping("/shopkeeper") Map<String,Object> shopkeeperData(HttpSession s) {
  Shop sh = ownShop(s);
  return Map.of("email", user(s).email, "shop", sh,
   "products", products.findAll().stream()
    .filter(p -> p.shop != null && p.shop.id.equals(sh.id)).toList());
 }
 @PutMapping("/shopkeeper/shop") Shop editOwnShop(@RequestBody Shop x, HttpSession s) {
  Shop a = ownShop(s);   // shopkeeper sirf apni dukaan ki photo/WhatsApp/naam badal sakta hai
  if (x.shopkeeperName != null) a.shopkeeperName = x.shopkeeperName;
  if (x.whatsapp != null) a.whatsapp = x.whatsapp;
  if (x.photo != null) a.photo = x.photo;
  return shops.save(a);
 }
 @PostMapping("/admins") Map<String,Object> createAdmin(@RequestBody Map<String,String> b, HttpSession s) {
  panel(s);
  String email = cleanEmail(b.get("email"));
  requireNewEmail(email);
  String shopId = b.getOrDefault("shopId", "");
  long sid;
  try { sid = Long.parseLong(shopId); }
  catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan select karein"); }
  if (!shops.existsById(sid))
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan nahi mili");
  Account a = new Account();
  a.email = email; a.pinHash = encoder.encode(cleanPin(b.get("pin")));
  a.role = "SHOPKEEPER"; a.jagah = 0; a.shopId = String.valueOf(sid); a.active = true;
  return accountView(accounts.save(a));
 }
 @PutMapping("/admins/{id}") Map<String,Object> updateAdmin(@PathVariable Long id,
   @RequestBody Map<String,String> b, HttpSession s) {
  panel(s);
  Account a = accounts.findById(id)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account nahi mila"));
  if (!"SHOPKEEPER".equals(a.role))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ye shopkeeper account nahi hai");
  if (b.containsKey("pin") && !b.get("pin").isBlank()) a.pinHash = encoder.encode(cleanPin(b.get("pin")));
  if (b.containsKey("active")) a.active = Boolean.parseBoolean(b.get("active"));
  if (b.containsKey("shopId")) {
   try {
    long sid = Long.parseLong(b.get("shopId"));
    if (!shops.existsById(sid)) throw new NumberFormatException();
    a.shopId = String.valueOf(sid);
   } catch (Exception e) {
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dukaan nahi mili");
   }
  }
  return accountView(accounts.save(a));
 }

 // ---------- Malik ownership: exactly 3 ranked Gmail slots ----------
 @GetMapping("/maliks") List<Map<String,Object>> maliks(HttpSession s) {
  panel(s);
  return accounts.findAll().stream()
   .filter(a -> a.active && isMalikRole(a) && a.jagah >= 1 && a.jagah <= 3)
   .sorted(Comparator.comparingInt(a -> a.jagah))
   .map(this::accountView).toList();
 }
 @PostMapping("/maliks") @Transactional Map<String,Object> addMalik(
   @RequestBody Map<String,String> b, HttpSession s) {
  Account caller = jagah1(s);   // only Jagah 1 manages maliks
  String email = cleanEmail(b.get("email"));
  requireNewEmail(email);
  int jagah;
  try { jagah = Integer.parseInt(b.getOrDefault("jagah", "2")); }
  catch (Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Jagah 1, 2 ya 3 select karein"); }
  if (jagah < 1 || jagah > 3)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Jagah 1, 2 ya 3 select karein");
  Optional<Account> holder = accounts.findAll().stream()
   .filter(a -> a.active && isMalikRole(a) && a.jagah == jagah).findFirst();
  if (jagah != 1 && holder.isPresent())
   throw new ResponseStatusException(HttpStatus.CONFLICT,
    "Jagah " + jagah + " pehle se bhari hai. Pehle us malik ko remove karein.");
  Account a = new Account();
  a.email = email; a.pinHash = encoder.encode(cleanPin(b.get("pin")));
  a.jagah = jagah; a.role = jagah == 1 ? "OWNER" : "MALIK"; a.active = true;
  accounts.save(a);
  if (jagah == 1) {
   // Ownership transfer: the previous Jagah 1 loses control at once.
   // The original owner's account stays in the database (inactive) as recovery.
   holder.ifPresent(old -> {
    if (!old.id.equals(a.id)) { old.active = false; old.jagah = 0; old.role = "MALIK"; accounts.save(old); }
   });
   if (!caller.id.equals(a.id)) s.invalidate();
  }
  return accountView(a);
 }
 @PutMapping("/maliks/{id}") @Transactional Map<String,Object> updateMalik(@PathVariable Long id,
   @RequestBody Map<String,String> b, HttpSession s) {
  Account caller = jagah1(s);
  Account a = accounts.findById(id)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Malik nahi mila"));
  if (!isMalikRole(a) || a.jagah < 1 || a.jagah > 3)
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ye malik slot nahi hai");
  if (b.containsKey("email") && !b.get("email").isBlank()) {
   String email = cleanEmail(b.get("email"));
   if (OWNER.equalsIgnoreCase(a.email) && !email.equalsIgnoreCase(a.email))
    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Asal malik ki Gmail change nahi hoti, ye recovery ke liye hai");
   if (!email.equalsIgnoreCase(a.email)) { requireNewEmail(email); a.email = email; }
  }
  if (b.containsKey("pin") && !b.get("pin").isBlank()) a.pinHash = encoder.encode(cleanPin(b.get("pin")));
  boolean deactivate = b.containsKey("active") && !Boolean.parseBoolean(b.get("active"));
  if (deactivate) { a.active = false; a.jagah = 0; if ("OWNER".equals(a.role)) a.role = "MALIK"; }
  accounts.save(a);
  if (deactivate) {
   recoverOriginalIfNeeded();
   if (caller.id.equals(a.id)) s.invalidate();
  }
  return accountView(a);
 }
 @DeleteMapping("/maliks/{id}") @Transactional void removeMalik(@PathVariable Long id, HttpSession s) {
  Account caller = jagah1(s);   // Jagah 2/3 can never remove anyone
  Account a = accounts.findById(id)
   .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Malik nahi mila"));
  if (!isMalikRole(a) || a.jagah < 1 || a.jagah > 3)
   throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ye malik slot nahi hai");
  boolean self = caller.id.equals(a.id);
  if (OWNER.equalsIgnoreCase(a.email)) {
   // Keep the original account as recovery; just free the slot.
   a.active = false; a.jagah = 0; a.role = "MALIK"; accounts.save(a);
  } else {
   accounts.delete(a);
  }
  recoverOriginalIfNeeded();   // Jagah 1 gone -> original owner is back in control
  if (self) s.invalidate();
 }
}
