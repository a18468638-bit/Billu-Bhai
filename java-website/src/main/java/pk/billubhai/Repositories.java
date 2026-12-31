package pk.billubhai;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
interface ShopRepo extends JpaRepository<Shop,Long>{}
interface ProductRepo extends JpaRepository<Product,Long>{}
interface SettingsRepo extends JpaRepository<StoreSettings,Long>{}
interface AccountRepo extends JpaRepository<Account,Long>{ Optional<Account> findByEmailIgnoreCase(String email); List<Account> findByShopId(String shopId); }
interface OrderRepo extends JpaRepository<PurchaseOrder,Long>{}
