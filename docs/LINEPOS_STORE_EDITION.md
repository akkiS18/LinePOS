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
| Tax | Simple sales tax / VAT %. v1: prices are tax-inclusive; receipts show "Incl. <tax> N%: amount" (sale/payment math unchanged) |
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
| 4 | Keyboard layout no longer forced to en-US (also removed from MainWindow constructor) | ✅ |
| 5 | English UI — all screens, dialogs, messages (scripted maps, 1 300+ strings) | ✅ |
| 6 | Receipts (58 mm, A4, customer statement), Excel exports, stickers in English; shop name/address on receipt header; thermal code page PC850 | ✅ |
| 7 | Store currency (`StoreCurrency`, `Cur`), cents everywhere, en-US culture, "d MMM yyyy" dates, smart number input (`Cur.Clean`), CBU USD rate + USD cost option off | ✅ |
| 8 | Sales tax / VAT % (`StoreProfile`), first-run **Store setup** dialog (currency, store name, address, tax), Settings → Store setup | ✅ |
| 9 | MSIX package: `desktop/packaging/` (AppxManifest, logos, `build-msix.sh <version>` → `packaging/out/LinePOS_<ver>_x64.msix`, self-contained win-x64, unsigned — the Store signs it) | ✅ |
| 10 | Store listing text `docs/store/LISTING.md`, privacy policy `docs/store/privacy-policy.html` (needs a public URL), 10 screenshots 1924×1152 light/dark `docs/store/screenshots/` | ✅ (policy not hosted yet) |
| 11 | **Staff and shifts** (`Staff/`, `Views/StaffDialogs.cs`): optional PIN sign-in (Owner / Manager / Cashier, unique 4-digit PINs), cashier needs a manager PIN for returns, price changes, product add/edit/delete and sees no profit/cost (AdminGate is staff-aware); optional shifts: opening cash, pay in/out, blind close, X/Z-report on screen and 58 mm printer; sales stamped with `staff_guid/staff_name/shift_guid`. Settings → Staff and shifts. Both off = old behaviour | ✅ |

## Open questions for the owner
- Thermal printers now use code page PC850 (ESC t 2) for accented letters — test on a real Xprinter/Epson before release.
- Tax added on top of prices (US style) is not in v1; only tax-inclusive breakdown.
- Support email: `sultonxojakalon@gmail.com` (`MainViewModel.SupportEmail`), set 2026-11-17.

## Last step
**2026-11-17:** step 11 staff and shifts (owner decisions: LinePOS first, staff mode optional with PIN, shifts optional but required for selling once on). Expected cash = opening + cash sales − cash returns + cash credit payments + pay in − pay out, counted by time window (one register). 92 tests pass; offscreen render check light/dark. Not yet ported to the Uzbek edition. Not yet tested by hand in the running app.
**2026-11-17:** step 10 done (listing, policy, screenshots; plural forms "1 item", due dates "28 Nov 2026", midnight-safe report test). Local install test not done: trusting the test certificate needs admin rights.
**2026-11-17:** step 9 done — LinePOS_1.0.0.0_x64.msix (76 MB) built; not yet installed/tested locally.
**2026-11-15:** steps 1–8 done. 82 tests pass. Offscreen render check of Register, Inventory, Credit, Reports, Store setup.
