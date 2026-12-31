# Billu Bhai Store — GitHub Page

Ye zip GitHub par upload karne ke liye hai. `index.html` root mein hai, GitHub Pages ka link isi se banega.

## GitHub par upload (Roman Urdu steps)
1. GitHub par **+ > New repository**, naam maslan `billu-bhai-store`, Public, Create.
2. Zip extract karo, repository mein **Add file > Upload files** se saari files upload karo — `index.html` root mein ho, folder ke andar na ho.
3. **Commit changes** dabao.
4. **Settings > Pages**, Branch `main`, folder `/ (root)`, **Save**.
5. Link is tarah banega: `https://tumhara-username.github.io/billu-bhai-store/`

## Login kaisay kaam karta hai
- **Malik Login (pehli baar):** Pehli baar Malik Login dabane par apni Gmail aur apna password khud set karein (password dobara likh kar confirm karein). Account ban jayega aur poora Control Panel khul jayega. Agli baar wohi Gmail + password lagega.
- **Shopkeeper Login:** Malik Control Panel > Shopkeeper Accounts mein har dukaan ke liye alag Gmail + password banata hai (Free Fire Tools, Trades, Brazil Sensi samait har dukaan ka alag). Shopkeeper login mein apni dukaan select karta hai, apni Gmail aur password likhta hai, sirf usi dukaan ka access milta hai — dukaan ki photo, WhatsApp, products aur prices woh khud badal sakta hai.
- Malik Control Panel mein saaray shopkeeper accounts dekh sakta hai (dukaan, Gmail, status), password reset kar sakta hai, account band/chalu kar sakta hai.
- Ghalat password 5 baar lagay to account 15 minute lock ho jata hai.
- Password file mein nahi likha hota; browser mein sirf uska hash (salted SHA-256) save hota hai.

## Zaroori limit
Ye login is browser ke liye hai, data is device/browser mein rehta hai. GitHub Pages static page hai — doosray phone/browser par wohi data nahi dikhega, aur har browser mein Malik setup alag hoga. Asli website (sab ke liye ek data, asal login) `java-website/` folder wali Java website hai, woh Java hosting (Render/Railway waghera) par chalegi. Java website chalane se pehle `OWNER_PIN` environment variable set karna lazmi hai.
