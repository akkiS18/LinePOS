# LinePOS — Microsoft Store edition (English, western markets)

Branch `edition/linepos-store` (worktree `C:\Users\Acer\Documents\POS_linepos`) is a **fork** of the Uzbek
desktop app "Line kassa" (`feature/desktop-redesign`, commit e18c82d). The Uzbek app is not touched from here.
Bug fixes that matter for both can be cherry-picked between the branches.

## Owner decisions (2026-11-15)
| Topic | Decision |
|---|---|
| Code | Separate fork (not a shared i18n codebase) |
| Language | English UI |
| Currency | One store currency chosen on first run ($, €, £, …). No USD rate / dual currency |
| Tax | Simple sales tax / VAT % (prices with or without tax), shown on receipts and reports |
| Phone sync | Hidden in v1 (Android app is Uzbek-only, not on Google Play) |
| Licensing | Microsoft Store license: 30-day free trial, then $99.99 one-time |

## Microsoft Store identity (Partner Center)
- Name: **LinePOS - Retail & Inventory** (MSIX or PWA app), Store ID `9P9R55DBH972`
- Package/Identity/Name: `Cipherdeveloper.LinePOS-RetailInventory`
- Publisher: `CN=2100FFB0-401A-40A2-9B60-ADDE5CA93E1D`, display name `Cipher developer`
- PFN: `Cipherdeveloper.LinePOS-RetailInventory_gnnfc1h1pvdyp`

## Plan / status
| # | Step | Status |
|---|---|---|
| 1 | Fork identity: data folder `%LOCALAPPDATA%\LinePOS`, title, Windows 10 SDK target | ✅ |
| 2 | Store licensing (`Services/StoreLicenseService.cs`): trial chip "N days left · Buy", lock screen "Your free trial has ended → Buy LinePOS"; activation PIN, Firebase kill switch, Telegram contact removed | ✅ |
| 3 | Phone sync hidden, local server not started (`Services/Edition.cs`) | ✅ |
| 4 | Keyboard layout no longer forced to en-US | ✅ |
| 5 | English UI — all screens, dialogs, messages | ⏳ |
| 6 | Receipts, Excel export, stickers in English | ⏳ |
| 7 | Single store currency + western number/date formats | ⏳ |
| 8 | Sales tax / VAT % | ⏳ |
| 9 | MSIX package (AppxManifest with the identity above, logos) | ⏳ |
| 10 | Privacy policy page, Store listing text, screenshots | ⏳ |

## Open questions for the owner
- Support email shown in the app: placeholder `support@linepos.app` (`MainViewModel.SupportEmail`) — replace with the real address.

## Last step
**2026-11-15:** steps 1–4 done (fork created, Store license service + tests, sync hidden).
