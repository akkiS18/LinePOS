# Telefon ilovasini maketga ko'chirish (Line kassa, Android)

**Maket (tasdiqlangan, 2026-11-17):** https://claude.ai/artifact/UMZN55UVrU8HoScxxTdhDq
— 30 ekran, "Yorug' mavzu" va "Qorong'i mavzu" sahifalari.

**Tarmoq:** `feature/mobile-redesign` (worktree `POS_mobile`). Asosiy papkadagi tasdiqlanmagan
"Elektromarket" / versionCode o'zgarishlari bu tarmoqqa **kiritilmagan**.

## Qoidalar
- Maketni ko'chirish = ekran tuzilishini maketga moslab qayta qurish, eski UI'ni faqat qayta bo'yash emas.
- Ranglar faqat `MaterialTheme.lk.*` tokenlaridan (`ui/theme/Theme.kt`). Qattiq `Color(0x…)` yozmang.
- "Bittadan tanlov" (segment) uchun `ui/components/LkSegmented` — egasi shu uslubni ma'qulladi.
- Chegirma alohida maydon emas: `priceAtSale` asl narxdan (`CartItemModel.listPrice`) past bo'ladi —
  desktop bilan bir xil, sinxron formati o'zgarmaydi.
- Pul formati: `formatSom()` → `386 000`.
- Har qadamdan keyin shu faylni **o'sha commit ichida** yangilang.

## Holat

| Maket ekrani | Holat | Fayl |
|---|---|---|
| Mavzu tokenlari, yorug'/qorong'i, Tizim/Yorug'/Qorong'i tanlovi | ✅ | `ui/theme/Theme.kt`, Sozlamalar → Ko'rinish |
| Yangi logo (ilova ikonkasi + ichki logo) | ✅ | `res/mipmap-*`, `res/drawable/ic_line_logo.xml` |
| Yuqori panel + pastki 5 bo'limli menyu | ✅ | `MainScreen.kt` |
| Kassa (Main) | ✅ | `ui/cashier/CashierLayout.kt` |
| Narx / miqdor / chegirma (Narx) | ✅ | `ui/cashier/EditCartItemDialog.kt` |
| Savatga chegirma, mijoz tanlash | ✅ | `ui/cashier/CashierSheets.kt` |
| To'lov (Tolov) | ✅ (printer belgisi printer bosqichida) | `ui/cashier/CheckoutPaymentDialog.kt` |
| Kutish, Topilmadi, Brak | ✅ (brak sababi maydoni yo'q — sotuv yozuvida izoh ustuni yo'q) | `ui/cashier/CashierFlowSheets.kt` |
| Skaner (kamera) | ⏳ | `scanner/CameraScannerDialog.kt` |
| Ombor (ombor tanlovi, KPI, chiplar, kam qolgan + buyurtma) | ✅ | `ui/products/OmborLayout.kt` |
| Tovar formasi | ✅ (rasm va stiker yo'q — bazada maydon/printer yo'q) | `ui/products/AddEditProductDialog.kt` |
| Kirim | ✅ (tannarx/narxni kirimda yangilash yo'q) | `OmborLayout.kt` → `KirimSheet` |
| Ko'chirish (bir nechta tovar) | ✅ | `ui/products/TransferSheet.kt` |
| Qarzlar, Mijoz, Mijoz formasi, To'lov qabul | ✅ (qarz chegarasi, odatiy muddat, to'lov izohi, to'lov cheki yo'q — bazada maydon/printer yo'q) | `ui/debt/DebtsScreen.kt` |
| Hisobot, Chek, Qaytarish, Eksport | ⏳ | |
| Sozlamalar ro'yxati, Chek printeri, Sinxron, Telegram, Admin PIN, Faollashtirish | ⏳ | |

## Oxirgi qadam
5-bosqich: Qarzlar bo'limi — ro'yxat, mijoz sahifasi (qo'ng'iroq, ko'chirma, harakatlar, ochiq nasiyalar), mijoz formasi, to'lov qabul (Naqd/Karta/Aralash).

## Kamchiliklar / keyingi ishlar
- Chek printeri (Bluetooth ESC/POS) hali kodda yo'q — maketdagi Printer ekrani bilan birga qilinadi.
- Admin PIN telefonda yo'q (desktopda bor).
- Tovarni o'chirish: ro'yxatda uzoq bosish yoki tovar formasidagi savat belgisi.
- Ilova nomi (launcher yorlig'i) o'zgartirilmadi: egasi "Line kassa" yoki "Elektromarket"ni tanlashi kerak.
