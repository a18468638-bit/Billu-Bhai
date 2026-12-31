# Billu Bhai Store

Amazon-style multi-shop bazaar. Frontend: HTML/CSS/vanilla JavaScript.
Backend: Java 17 + Spring Boot + H2 database. Roman Urdu UI, prices in PKR.

## Chrome test preview (phone par test karne ke liye)
1. Zip extract karein.
2. `preview.html` file par tap karein aur Chrome mein kholein.
3. Bas — poori dukaan, cart, order, Malik/Shopkeeper login aur Control Panel
   test ho jayega, internet ke baghair bhi.
4. Upar peeli patti par likha hoga: "TEST PREVIEW — data sirf is browser
   mein save hota hai." Matlab products/orders sirf usi phone/browser mein
   rahenge; asli website par nahi jayenge. "Test data reset karein" button
   se sab fresh ho jata hai.
5. Malik login wohi hai: Gmail `azharkhanbuai242@gmail.com`, initial PIN
   `(apna OWNER_PIN set karein)` (change nahi kiya gaya).

## Run locally (asli website)
1. Install Java 17+ and Maven.
2. In this folder run: `mvn spring-boot:run`
3. Open `http://localhost:8080`.

Owner login (Malik Login button):
- Gmail: `azharkhanbuai242@gmail.com`
- Initial PIN: `(apna OWNER_PIN set karein)`

AZHAR already has this Gmail and initial PIN and chose to keep them unchanged.
You may still override the PIN on the very first startup by setting the
environment variable `OWNER_PIN` before first run, and any malik can change
their own PIN later from the panel API (`POST /api/change-pin`).

The H2 database is stored under `./data`. Back it up regularly.
Uploaded product images are stored under `./uploads` and served at `/uploads/...`.

## Included
- 10 placeholder shops (Dukaan 1–10), each with colour, shopkeeper name and
  WhatsApp number. Owner renames/reorders/hides them.
- Category tabs are their own pages/shops: "All Products" (everything),
  "General Products" (that category only), and dedicated seeded shops
  "Free Fire Tools", "Trades" and "Brazil Sensi" — tapping a tab opens that
  shop's page with only its products (products of that category appear there
  too). These are normal shops: owner sets photo/WhatsApp/shopkeeper or
  renames them in the Control Panel; the tab still finds them.
- Multi-page storefront: bazaar home page; tapping a shop opens that shop's
  own page (only its products, shopkeeper name, direct WhatsApp contact,
  back button); tapping a product opens its product page. Billu Bhai's photo
  is the header logo and hero image (`static/billu-bhai.jpg`; embedded in
  preview.html so it works offline).
- Storefront: search, category filter (General Products, Free Fire Tools,
  Trades, Brazil Sensei), product cards with discount badge and Rs price,
  cart drawer with order checkout (stock decrement) and a WhatsApp button
  that sends the cart order directly to the shopkeeper, green
  "WhatsApp par order karein" button on every product, footer WhatsApp.
- Owner Control Panel (maliks only, never shown to customers): store name,
  WhatsApp, delivery charges, orders on/off, shopkeeper-login show/hide,
  shops/products/orders full management, shopkeeper accounts.
- Shopkeeper admins: one per shop, PIN set by owner. A shopkeeper can ONLY
  add a new product (name, price, stock, category, WhatsApp, photo) in his
  own shop. Edit/delete/orders/settings are blocked on the server.
- Malik ownership — exactly 3 ranked Gmail slots:
  - Jagah 1 is the biggest owner. Only Jagah 1 can add/change/remove maliks.
  - Jagah 2 and 3 get the full Control Panel but cannot remove anyone.
  - The three cannot remove each other.
  - Website sale: adding the buyer's Gmail at Jagah 1 makes him owner and
    switches off the previous Jagah 1's control immediately.
  - Recovery: if Jagah 1 is removed/deactivated, the original owner
    (`azharkhanbuai242@gmail.com`) regains control automatically.
  - Keep PINs safe: after a Jagah 1 transfer, the new owner logs in with
    Gmail + PIN via Malik Login.
- PIN hashes use BCrypt; five failed attempts trigger a 15-minute lockout.
- Product photo uploads are image-only (JPG/PNG/WEBP/GIF, checked by content
  type and file signature), max 4 MB.

## Production checklist
Before public launch:
- Use HTTPS, a managed database, backups, secure secrets, rate limiting,
  CSRF protection, audit logs and monitoring.
- Configure a persistent upload store and scan uploaded files.
- Never expose the H2 console publicly.
- Test the full flow (login, product add with photo, order, malik transfer)
  on the real hosting before selling anything.

## Final touch (2026-12-31)
- Products saaf grid mein hain: har product apna card, photo upar, price photo ke neeche, mobile par 2 columns, desktop par 3.
- Har dukaan ki photo: Control Panel > Shops mein photo lagayein; home par dukaan card aur dukaan page ke banner par nazar aayegi. Photo na ho to dukaan ke naam ka pehla harf rang ke saath dikhega.
- Control Panel mein har choti cheez badal sakte hain: store name, logo photo, banner photo/title/text, footer text, WhatsApp, delivery charges, dukaan ki photo/naam/rang/shopkeeper/WhatsApp/tartib, product ki photo/naam/price/discount/stock/category/detail/WhatsApp.
- Har shopkeeper ka apna alag WhatsApp number hai (har dukaan ka apna). Shopkeeper apni dukaan ki photo, naam aur WhatsApp khud badal sakta hai, aur apni marzi ki price par product (photo ke saath) add kar sakta hai. Malik bhi sab add/edit kar sakta hai.

## Login (2026-12-31 update)
- Malik Login: Gmail + password, poora Control Panel khulta hai.
- Shopkeeper Login: pehle apni dukaan select karein (Free Fire Tools, Trades,
  Brazil Sensi samait har dukaan), phir apni Gmail + password. Har dukaan ka
  shopkeeper account alag Gmail + password rakhta hai aur sirf usi dukaan ka
  access milta hai. Ghalat dukaan select karne par login reject ho jata hai.
- Malik Control Panel > Shopkeeper Accounts mein saaray shopkeeper accounts
  dekh sakta hai (dukaan, Gmail, status), naya account bana sakta hai,
  password reset kar sakta hai, account band/chalu kar sakta hai.
- GitHub wali public page par pehli baar Malik apna Gmail + password khud
  set karta hai (file mein koi PIN/password nahi hota; browser mein sirf
  salted hash save hota hai). Ye login is browser ke liye hai, data is
  device/browser mein rehta hai; asli website Java hosting par sab ke liye
  ek hoga.
