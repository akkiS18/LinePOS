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
| To'lov (Tolov) | ✅ ("Chek chop etish" belgisi = avtomatik chop etish sozlamasi) | `ui/cashier/CheckoutPaymentDialog.kt` |
| Kutish, Topilmadi, Brak | ✅ (brak sababi maydoni yo'q — sotuv yozuvida izoh ustuni yo'q) | `ui/cashier/CashierFlowSheets.kt` |
| Skaner (kamera) | ✅ ramka + chiroq; kassada "Ketma-ket / Bittadan" (ketma-ketda oyna ochiq qoladi, pastda oxirgi tovar va "Savatga qaytish · N xil"; kod topilmasa skaner yopilib "Topilmadi" chiqadi). Boshqa joylarda avvalgidek bittadan | `scanner/CameraScannerDialog.kt`, `CashierScreen.kt` |
| Ombor (ombor tanlovi, KPI, chiplar, kam qolgan + buyurtma) | ✅ | `ui/products/OmborLayout.kt` |
| Tovar formasi | ✅ (rasm, "Saqlagach stiker chop etish", tahrirda Stiker tugmasi) | `ui/products/AddEditProductDialog.kt` |
| Stiker chop etish + Stiker printeri | ✅ (Bluetooth TSPL, 203 dpi rasm; desktop joylashuvi) | `ui/printing/StickerScreens.kt`, `printing/` |
| Chek printeri (22) | ✅ (Bluetooth ESC/POS, chek rasm sifatida; savdodan keyin avtomatik, nasiyada 2 nusxa, qarz to'lovi cheki) | `ui/printing/ReceiptPrinterScreen.kt`, `printing/Receipt.kt` |
| Kirim | ✅ (tannarx/narxni kirimda yangilash yo'q) | `OmborLayout.kt` → `KirimSheet` |
| Ko'chirish (bir nechta tovar) | ✅ | `ui/products/TransferSheet.kt` |
| Qarzlar, Mijoz, Mijoz formasi, To'lov qabul | ✅ (qarz chegarasi, odatiy muddat, to'lov izohi yo'q — bazada maydon yo'q; to'lov cheki bor) | `ui/debt/DebtsScreen.kt` |
| Hisobot (davr segmenti, savdo/foyda, 6 ko'rsatkich, cheklar) | ✅ | `ui/reports/ReportsScreen.kt` |
| Chek sahifasi | ✅ (Ulashish + chekni qayta chop etish) | `ReportsScreen.kt` → `ReceiptPage` |
| Qaytarish so'rovi | ✅ (faqat ko'rinish; hisob va sinxron mantig'i o'zgarmagan) | `ui/reports/ReturnDialog.kt` |
| Sana oralig'i / Eksport | ✅ (Telegramga yuborish yo'q) | `ReportsScreen.kt` → `RangeExportSheet` |
| Sozlamalar ro'yxati (guruhlar, holat matnlari, Ko'rinish) | ✅ | `ui/settings/SettingsScreen.kt`, `SettingsParts.kt` |
| Wi‑Fi sinxron sahifasi (23): holat kartasi, Hozir sinxronlash, Jurnal | ✅ (jurnal ilova ochiq paytdagi voqealar; "Avtomatik sinxron" tugmasi yo'q — sinxron doim jonli) | `SettingsScreen.kt`, `ui/sync/SyncParts.kt` |
| Kompyuterga ulash (32) | ✅ faqat ko'rinish (QR, IP + kod; yangi kompyuterni avtomatik qidirish protokolda yo'q) | `ui/sync/WifiSyncDialog.kt` |
| Qaysi tahrir saqlansin (34) | ✅ faqat ko'rinish | `ui/sync/SyncParts.kt` → `SyncConflictCard` |
| Telegram zaxira (24) | ✅ ("Oxirgi zaxiralar" o'rniga oxirgi bitta zaxira — tarix saqlanmaydi; bot ulash 2 qadami va .db ulashish saqlangan) | `SettingsScreen.kt` |
| Do'kon paroli (33) | ✅ (ulashish tugmasi qo'shimcha) | `SettingsScreen.kt` |
| Yordam | ✅ maketsiz, shu uslubda: telefon/Telegram qatorlari + nusxalash | `SettingsScreen.kt`, `SettingsParts.kt` |
| Dollar kursi (faqat ko'rsatish + Markaziy bankdan yangilash), Karta xizmat haqi oynasi | ✅ | `ui/settings/SettingsSheets.kt` |
| Ilova nomi | ✅ ilova ichida matn yo'q (faqat logo). Launcher yorlig'i: "SMART kassa" (debug: "SMART kassa (Test)") — 2026-11-19 egasi: bo'sh yorliqda telefon menyusida ilova nomsiz qolardi | `build.gradle.kts`, `MainScreen.kt` |
| Tovar rasmi: kamera/galereya, 1:1 kesish, Ombor + forma + kassa qidiruvida ko'rsatish (telefon ichida) | ✅ Wi‑Fi orqali ikki tomonlama sinxron (`data/sync/ProductImageSync.kt`, kompyuterda `Sync/ProductImageSync.cs`, protokol: `sync/README.md`) | `data/image/ProductImages.kt`, `ui/products/ProductPhoto.kt`, `ui/components/ProductThumb.kt` |
| Admin PIN (25) | 🟡 raqam paneli ekrani tayyor va faollashtirishda ishlatiladi; tannarx/foyda/katta chegirmani PIN bilan yopish hali yo'q (egasi qarori kerak) | `ui/licensing/PinPadScreen.kt` |
| Faollashtirish (26) | ✅ ilova nomisiz (faqat logo). Yangi: "So'rov yuborish" — `/devices/{id}/request` + bo'sh bo'lsa `customName = "Do'kon · telefon"` (admin ilovasida ko'rinadi); admin yoqsa ilova o'zi ochiladi. "Parol bilan ochish" va logoga 3 marta bosish — avvalgi mantiq | `ui/licensing/ActivationScreen.kt`, `DeviceLicensingManager.sendActivationRequest` |

## Oxirgi qadam
2026-11-27 — release 1.1.2 (`versionCode = 9`, `SMART_kassa_1.1.2.apk`) va Elektromarket 2.1.0 (`Elektromarket_2.1.0.apk`):
- Tovar formasi (`AddEditProductDialog`): yuqori sarlavha paneliga `statusBarsPadding()` qo'shildi (tugmalar status barga chiqib ketmaydi).
- Tannarx valyutasi (`so'm ⇄ $`): `CurrencyRepository` orqali oxirgi tanlangan valyuta saqlab qolinadi (`KEY_LAST_COST_CURRENCY`) — keyingi yangi tovar yoki tannarxi 0 bo'lgan tovar tahririda ham shu valyuta ochiladi.
- Kam qolish chegarasi: input bo'sh ochiladi (placeholder `"ixtiyoriy"`), label `"Kam qolish chegarasi (standart: 3)"`, bo'sh qoldirilsa saqlashda `3.0` qo'yiladi.
- `smartKassa` (`uz.pos.electro.test`) va `elektromarket` (`uz.pos.electro`) uchun Gradle product flavor'lari va alohida resurslar sozlandi. Fayllar: `POS/PROD/SMART_kassa_1.1.2.apk`, `POS/PROD/Elektromarket_2.1.0.apk`.

2026-11-19 — release 1.1.1 (versionCode 8): launcher yorlig'i "SMART kassa" (1.1.0 da bo'sh edi). Fayl: `POS/PROD/SMART_kassa_1.1.1.apk`.

2026-11-19 — release 1.1.0 (versionCode 7): egasi telefonda eski skanerni ko'rdi (yangi skaner faqat `Line_kassa_maket_test_9.apk`da bor edi).
Ishchi `SMART_kassa_1.0.4.apk` ham `uz.pos.electro.test` paketi va debug kalit bilan imzolangan — release shu paket/kalit bilan
yig'ildi, versionCode 6 → 7, ishchi ilova ustidan yangilanadi (Room bazasi versiyasi 14, o'zgarmagan). Fayl: `POS/PROD/Line_kassa_1.1.0.apk`.

7-bosqich: Sozlamalar — maketdagi ro'yxat; Telegram/parol/sinxron/yordam alohida ichki sahifalarga o'tkazildi (mantiq o'zgarmagan).

## Kamchiliklar / keyingi ishlar
- Admin PIN: nimalarni yopishi (tannarx, foyda, katta chegirma) va PIN qayerda saqlanishi — egasi bilan kelishish kerak.
- Tovarni o'chirish: ro'yxatda uzoq bosish yoki tovar formasidagi savat belgisi.
- Yangi maket qismlari (2026-11-18, 36 ekran): hammasi kodlandi.
- Chek: haqiqiy printerda sinov kerak — 58/80 mm kengligi, kesish buyrug'i, logotip ko'rinishi.
- Stiker: haqiqiy printerda sinov kerak — BITMAP qutbi (0 = qora), surish va 180° aylantirish.
