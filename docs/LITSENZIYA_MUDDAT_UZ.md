# Bo'lib to'lash litsenziyasi (desktop 1.1.7+)

Faqat dasturchi uchun. Kod: `desktop/PosElectro.Desktop/Services/LicenseRules.cs`, `DeviceLicensingService.cs`,
admin ilovada `admin/.../util/UnlockCode.kt` va `DashboardScreen.kt` (LicenseDialog).

## Qoidalar
| Holat | Natija |
|---|---|
| `paidUntil` yo'q (cheksiz) | Eski xatti-harakat: faqat aktivatsiya + masofaviy blok. Internetsiz ham doim ishlaydi. |
| `paidUntil` o'tdi | Internetsiz ham qulflanadi: "To'lov muddati tugadi". |
| Oxirgi Firebase tekshiruvidan `offlineDays` (standart 7) kun o'tdi | "Internetga ulaning". Internet chiqsa o'zi ochiladi. |
| Windows soati dastur ko'rgan vaqtdan 24 soatdan ko'p orqada | "Kompyuter sanasi noto'g'ri". Internetda server vaqti bilan tiklanadi. |
| Admin `isActivated=false` qildi | "Dastur bloklangan". Endi aktivatsiya paroli ochmaydi — faqat admin yoqsa yoki telefon kodi. |

Oflayn limit va soat tekshiruvi **faqat muddatli** qurilmalarga qo'llanadi. Muddat o'tishiga 3 kun yoki oflayn
limitga 2 kun qolganda yuqori panelda sariq ogohlantirish chiqadi.

## Firebase: `devices/{id}`
- `paidUntil` — ms (admin ilova yozadi) yoki `"2027-01-20"` (Console'da qo'lda). O'chirilsa — cheksiz.
- `offlineDays` — ixtiyoriy, son (standart 7).
- `lockReason` — kassa o'zi yozadi (`None`, `PaymentExpired`, `OfflineTooLong`, ...).

## Telefon kodi (internetsiz ochish)
8 raqam = HMAC(deviceId | Toshkent kuni | kunlar soni). 3/7/15/30 kun. Berilgan kuni va ertasi kiritiladi,
har bir kod bir marta ishlaydi, faqat o'sha kompyuterda. Kod muddat va oflayn limitni shu sanagacha bekor qiladi,
masofaviy blokni ham yechadi (internet chiqqanda Firebase'ga `isActivated=true` yozadi).
Kalit C# va Kotlin'da bir xil bo'lishi shart — test vektori `LicenseRulesTests` va `UnlockCodeTest` da.

## O'rnatish tartibi (muddatli mijoz)
1. Kassani internetga ulab, aktivatsiya paroli bilan oching.
2. Admin ilova → qurilma → "TO'LOV MUDDATI" → sana qo'ying (masalan keyingi to'lov kuni).
3. Kassa 5–10 soniyada muddatni oladi. Tekshirish: admin ilovada `lockReason` bo'sh/None, muddat ko'rinadi.
4. To'lov qilinsa: "+1 oy" yoki "Sana tanlash". To'liq to'lansa: "Cheksiz".

Muhim: muddat kassaga **internet orqali** yetib boradi. Kassa muddatni hech olmagan bo'lsa (o'rnatgandan keyin
darhol internetsiz qolsa), u cheksiz ishlaydi — shuning uchun 3-qadamni o'rnatish joyida tekshiring.
