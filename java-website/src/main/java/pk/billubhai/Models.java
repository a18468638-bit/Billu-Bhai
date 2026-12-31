package pk.billubhai;
import jakarta.persistence.*;
import java.time.Instant;
@Entity class Shop {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public String name, colour, shopkeeperName, whatsapp;
 /** Seeded category-shop key (free-fire-tools / trades / brazil-sensi); blank for normal shops. Kept when the owner renames the shop. */
 public String categoryKey="";
 @Column(length=4000) public String photo;
 public int sortOrder; public boolean visible=true;
}
@Entity class Product {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public String name, description, category, whatsapp;
 @Column(length=4000) public String photo;
 public long price; public int discount, stock;
 @ManyToOne public Shop shop;
}
@Entity class StoreSettings {
 @Id public Long id=1L;
 public String storeName="Billu Bhai Store", whatsapp="", deliveryCharges="0";
 @Column(length=4000) public String logoPhoto="", heroPhoto="";
 public String heroTitle="Har cheez, aik hi dukaan par.", heroText="Asaan shopping • WhatsApp support", footerText="Pakistan";
 public boolean ordersEnabled=true, shopkeeperLoginVisible=true;
 /** True once the Free Fire Tools / Trades / Brazil Sensi shops have been seeded (seed once only). */
 public boolean categoryShopsSeeded;
}
@Entity class Account {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(unique=true) public String email;
 public String pinHash, role, shopId;
 /** Malik rank: 1 = biggest owner, 2 and 3 = full-panel maliks. 0 = shopkeeper / no slot. */
 public int jagah;
 /** True until the owner replaces a generated/known first PIN. */
 public boolean mustChangePin;
 public int failedAttempts; public Instant lockedUntil;
 public boolean active=true;
}
@Entity class PurchaseOrder {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public String customerName, phone, address, status="New";
 @Column(length=4000) public String itemsJson;
 public long total, delivery;
 public Instant createdAt=Instant.now();
}
