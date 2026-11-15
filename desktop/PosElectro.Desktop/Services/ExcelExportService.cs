using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Text;
using System.Windows;
using Microsoft.Win32;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Models;

namespace PosElectro.Desktop.Services
{
    public class ExcelExportService
    {
        public static bool ExportReport(
            string periodTitle, 
            double totalRevenue, 
            double totalCost, 
            double netProfit, 
            int salesCount, 
            List<SaleReportItem> items,
            string categoryTitle = "All",
            string warehouseTitle = "All warehouses",
            PosElectro.Desktop.Debt.DebtPeriodSummary? debtSummary = null)
        {
            try
            {
                var saveDialog = new SaveFileDialog
                {
                    Filter = "Excel file (*.xls)|*.xls|All files (*.*)|*.*",
                    FileName = $"LinePOS_Report_{DateTime.Now:yyyyMMdd_HHmm}.xls",
                    Title = "Save Excel report"
                };

                if (saveDialog.ShowDialog() != true)
                {
                    return false;
                }

                var filePath = saveDialog.FileName;
                var html = new StringBuilder();

                html.Append(@"<html xmlns:o=""urn:schemas-microsoft-com:office:office"" xmlns:x=""urn:schemas-microsoft-com:office:excel"" xmlns=""http://www.w3.org/TR/REC-html40"">
<head>
    <meta http-equiv=""Content-Type"" content=""text/html; charset=UTF-8"">
    <!--[if gte mso 9]>
    <xml>
    <x:ExcelWorkbook>
    <x:ExcelWorksheets>
    <x:ExcelWorksheet>
    <x:Name>Sales Report</x:Name>
    <x:WorksheetOptions><x:DisplayGridlines/></x:WorksheetOptions>
    </x:ExcelWorksheet>
    </x:ExcelWorksheets>
    </x:ExcelWorkbook>
    </xml>
    <![endif]-->
    <style>
        body { font-family: Calibri, Arial, sans-serif; }
        .title { font-size: 16pt; font-weight: bold; color: #1E3A8A; }
        .header { background-color: #10B981; color: #ffffff; font-weight: bold; text-align: center; border: 1px solid #000000; }
        .kpi-title { font-weight: bold; background-color: #F1F5F9; }
        .kpi-val { font-weight: bold; }
        .profit-val { font-weight: bold; color: #10B981; }
        td { padding: 6px 10px; border: 1px solid #CBD5E1; }
        .num { text-align: right; }
        .center { text-align: center; }
    </style>
</head>
<body>
    <table>
        <tr>
            <td colspan=""13"" class=""title"" style=""border:none;"">LINEPOS - SALES AND PROFIT REPORT</td>
        </tr>
        <tr>
            <td colspan=""13"" style=""border:none; font-size: 11pt;""><b>Hisobot davri:</b> " + periodTitle + @"</td>
        </tr>
        <tr>
            <td colspan=""13"" style=""border:none; font-size: 10pt;""><b>Kategoriya:</b> " + categoryTitle + @" | <b>Warehouse:</b> " + warehouseTitle + @"</td>
        </tr>
        <tr>
            <td colspan=""13"" style=""border:none; font-size: 10pt; color: #64748B;""><b>Created:</b> " + DateTime.Now.ToString("d MMM yyyy HH:mm") + @"</td>
        </tr>
        <tr><td colspan=""13"" style=""border:none;""></td></tr>
        
        <!-- KPI Xulosa -->
        <tr>
            <td colspan=""5"" class=""kpi-title"">FINANCIAL SUMMARY</td>
            <td colspan=""8"" class=""kpi-title"">VALUE</td>
        </tr>
        <tr>
            <td colspan=""5"">Total revenue:</td>
            <td colspan=""8"" class=""kpi-val"">" + Cur.F(totalRevenue) + @"</td>
        </tr>
        <tr>
            <td colspan=""5"">Total cost:</td>
            <td colspan=""8"" class=""kpi-val"">" + Cur.F(totalCost) + @"</td>
        </tr>
        <tr>
            <td colspan=""5"">Net profit (after card fees):</td>
            <td colspan=""8"" class=""profit-val"">" + Cur.F(netProfit) + @"</td>
        </tr>
        <tr>
            <td colspan=""5"">Margin:</td>
            <td colspan=""8"" class=""kpi-val"">" + (totalRevenue > 0 ? $"{(netProfit / totalRevenue * 100):0.0}%" : "0%") + @"</td>
        </tr>
        <tr>
            <td colspan=""5"">Number of receipts:</td>
            <td colspan=""8"" class=""kpi-val"">" + salesCount + @"</td>
        </tr>");

                if (debtSummary != null)
                {
                    double cashflow = items.Sum(i => i.CashAmount + i.CardAmount) + debtSummary.NetDebtCollectedTotalUz;
                    html.Append($@"
        <tr><td colspan=""13"" style=""border:none;""></td></tr>
        <tr>
            <td colspan=""5"" class=""kpi-title"" style=""background-color:#E2E8F0;"">CUSTOMER ACCOUNTS AND CASH FLOW</td>
            <td colspan=""8"" class=""kpi-title"" style=""background-color:#E2E8F0;"">VALUE</td>
        </tr>
        <tr>
            <td colspan=""5"">New credit sales:</td>
            <td colspan=""8"" class=""kpi-val"">{Cur.F(debtSummary.NewDebtIssuedUz)}</td>
        </tr>
        <tr>
            <td colspan=""5"">Collected from customers:</td>
            <td colspan=""8"" class=""kpi-val"">{Cur.F(debtSummary.NetDebtCollectedTotalUz)} (cash: {Cur.N(debtSummary.NetDebtCashCollectedUz)}, card: {Cur.N(debtSummary.NetDebtCardCollectedUz)})</td>
        </tr>
        <tr>
            <td colspan=""5"">Card fees on collections:</td>
            <td colspan=""8"" class=""kpi-val"">{Cur.F(debtSummary.NetDebtFeeUz)}</td>
        </tr>
        <tr>
            <td colspan=""5"">Balances settled by returns:</td>
            <td colspan=""8"" class=""kpi-val"">{Cur.F(debtSummary.DebtReturnOffsetUz)}</td>
        </tr>
        <tr>
            <td colspan=""5"">Cash flow (sales + collections):</td>
            <td colspan=""8"" class=""kpi-val"" style=""color:#0284C7;"">{Cur.F(cashflow)}</td>
        </tr>
        <tr>
            <td colspan=""5"">Owed by customers at period end:</td>
            <td colspan=""8"" class=""kpi-val"" style=""color:#DC2626;"">{Cur.F(debtSummary.ClosingDebtUz)} ({debtSummary.ActiveDebtorsCount} customers)</td>
        </tr>
        <tr>
            <td colspan=""5"">Customer credit at period end:</td>
            <td colspan=""8"" class=""kpi-val"" style=""color:#7C3AED;"">{Cur.F(debtSummary.ClosingCreditUz)}</td>
        </tr>");
                }

                html.Append(@"
        <tr><td colspan=""13"" style=""border:none;""></td></tr>

        <!-- Jadval sarlavhasi -->
        <tr class=""header"">
            <td>№</td>
            <td>Date and time</td>
            <td>Receipt #</td>
            <td>Warehouse</td>
            <td>Category</td>
            <td>Product</td>
            <td>Unit</td>
            <td>Qty</td>
            <td>Cost</td>
            <td>Price</td>
            <td>Total</td>
            <td>On account</td>
            <td>Profit / effect</td>
        </tr>");

                for (int i = 0; i < items.Count; i++)
                {
                    var item = items[i];
                    var qtyStr = item.Quantity % 1.0 == 0 ? ((long)item.Quantity).ToString() : item.Quantity.ToString("0.##");
                    var costLabel = item.CostCurrency == "USD"
                        ? $"{Cur.F(item.CostPrice)}"
                        : Cur.N(item.CostPrice);
                    var whLabel = string.IsNullOrWhiteSpace(item.WarehouseName) ? "Main warehouse" : item.WarehouseName;
                    var debtLabel = item.DebtAmount > 0 ? Cur.N(item.DebtAmount) : "-";

                    html.Append($@"
        <tr>
            <td class=""center"">{i + 1}</td>
            <td>{item.DateTime:d MMM yyyy HH:mm}</td>
            <td class=""center"">#{item.ReceiptNumber}</td>
            <td>{whLabel}</td>
            <td>{item.Category}</td>
            <td><b>{item.ProductName}</b></td>
            <td class=""center"">{item.UnitDisplay}</td>
            <td class=""center"">{qtyStr}</td>
            <td class=""num"">{costLabel}</td>
            <td class=""num"">{Cur.N(item.SellingPrice)}</td>
            <td class=""num""><b>{Cur.N(item.TotalPrice)}</b></td>
            <td class=""num"">{debtLabel}</td>
            <td class=""num"" style=""color:#10B981;""><b>{Cur.N(item.Profit)}</b></td>
        </tr>");
                }

                html.Append(@"
    </table>
</body>
</html>");

                File.WriteAllText(filePath, html.ToString(), Encoding.UTF8);

                var result = MessageBox.Show(
                    $"Report saved!\n\nOpen it in Excel now?",
                    "Excel export",
                    MessageBoxButton.YesNo,
                    MessageBoxImage.Information);

                if (result == MessageBoxResult.Yes)
                {
                    Process.Start(new ProcessStartInfo(filePath) { UseShellExecute = true });
                }

                return true;
            }
            catch (Exception ex)
            {
                MessageBox.Show($"Excel export failed:\n{ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
                return false;
            }
        }

        /// <summary>
        /// Kam qolgan tovarlar ichidan buyurtma uchun tanlangan ro'yxatni chiroyli Excel (.xls) qilib saqlash.
        /// </summary>
        public static bool ExportReorderList(List<Product> items, string warehouseTitle = "All warehouses")
        {
            try
            {
                if (items == null || items.Count == 0)
                {
                    MessageBox.Show("No products selected for reordering!", "Warning", MessageBoxButton.OK, MessageBoxImage.Warning);
                    return false;
                }

                var saveDialog = new SaveFileDialog
                {
                    Filter = "Excel file (*.xls)|*.xls|All files (*.*)|*.*",
                    FileName = $"LinePOS_Reorder_List_{DateTime.Now:yyyyMMdd_HHmm}.xls",
                    Title = "Save reorder list to Excel"
                };

                if (saveDialog.ShowDialog() != true)
                {
                    return false;
                }

                var filePath = saveDialog.FileName;
                var html = new StringBuilder();

                html.Append(@"<html xmlns:o=""urn:schemas-microsoft-com:office:office"" xmlns:x=""urn:schemas-microsoft-com:office:excel"" xmlns=""http://www.w3.org/TR/REC-html40"">
<head>
    <meta http-equiv=""Content-Type"" content=""text/html; charset=UTF-8"">
    <!--[if gte mso 9]>
    <xml>
    <x:ExcelWorkbook>
    <x:ExcelWorksheets>
    <x:ExcelWorksheet>
    <x:Name>Reorder List</x:Name>
    <x:WorksheetOptions><x:DisplayGridlines/></x:WorksheetOptions>
    </x:ExcelWorksheet>
    </x:ExcelWorksheets>
    </x:ExcelWorkbook>
    </xml>
    <![endif]-->
    <style>
        body { font-family: Calibri, Arial, sans-serif; }
        .title { font-size: 16pt; font-weight: bold; color: #0B6477; }
        .header { background-color: #0B6477; color: #ffffff; font-weight: bold; text-align: center; border: 1px solid #000000; }
        .kpi-title { font-weight: bold; background-color: #F1F5F9; }
        .kpi-val { font-weight: bold; color: #0284C7; }
        td { padding: 6px 10px; border: 1px solid #CBD5E1; }
        .num { text-align: right; }
        .center { text-align: center; }
        .reorder-box { background-color: #FEF3C7; text-align: center; font-weight: bold; }
    </style>
</head>
<body>
    <table>
        <tr>
            <td colspan=""9"" class=""title"" style=""border:none;"">LINEPOS - REORDER LIST</td>
        </tr>
        <tr>
            <td colspan=""9"" style=""border:none; font-size: 11pt;""><b>Warehouse:</b> " + warehouseTitle + @"</td>
        </tr>
        <tr>
            <td colspan=""9"" style=""border:none; font-size: 10pt; color: #64748B;""><b>Created:</b> " + DateTime.Now.ToString("d MMM yyyy HH:mm") + @" | <b>Products:</b> " + items.Count + @"</td>
        </tr>
        <tr><td colspan=""9"" style=""border:none;""></td></tr>
        
        <tr class=""header"">
            <th style=""width: 40px; background-color: #0B6477; color: #ffffff;"">#</th>
            <th style=""width: 140px; background-color: #0B6477; color: #ffffff;"">Barcode</th>
            <th style=""width: 300px; background-color: #0B6477; color: #ffffff;"">Product</th>
            <th style=""width: 150px; background-color: #0B6477; color: #ffffff;"">Category</th>
            <th style=""width: 100px; background-color: #0B6477; color: #ffffff;"">In stock</th>
            <th style=""width: 80px; background-color: #0B6477; color: #ffffff;"">Unit</th>
            <th style=""width: 120px; background-color: #0B6477; color: #ffffff;"">Cost</th>
            <th style=""width: 130px; background-color: #D97706; color: #ffffff;"">Order qty</th>
            <th style=""width: 200px; background-color: #0B6477; color: #ffffff;"">Notes / supplier</th>
        </tr>");

                for (int i = 0; i < items.Count; i++)
                {
                    var item = items[i];
                    var costDisplay = Cur.F(item.CostPrice);
                    var barcodeStr = string.IsNullOrWhiteSpace(item.Barcode) ? "—" : item.Barcode;

                    html.Append($@"
        <tr>
            <td class=""center"">{i + 1}</td>
            <td class=""center"">{barcodeStr}</td>
            <td><b>{item.Name}</b></td>
            <td>{item.Category}</td>
            <td class=""num"" style=""color: #EF4444; font-weight: bold;"">{item.StockQuantity}</td>
            <td class=""center"">{item.UnitDisplay}</td>
            <td class=""num"">{costDisplay}</td>
            <td class=""reorder-box""></td>
            <td>{item.Note}</td>
        </tr>");
                }

                html.Append(@"
    </table>
</body>
</html>");

                File.WriteAllText(filePath, html.ToString(), Encoding.UTF8);

                var result = MessageBox.Show(
                    $"Reorder list saved!\n\nOpen it in Excel now?",
                    "Excel export",
                    MessageBoxButton.YesNo,
                    MessageBoxImage.Information);

                if (result == MessageBoxResult.Yes)
                {
                    Process.Start(new ProcessStartInfo(filePath) { UseShellExecute = true });
                }

                return true;
            }
            catch (Exception ex)
            {
                MessageBox.Show($"Excel export failed:\n{ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
                return false;
            }
        }
            /// <summary>
        /// Ombordagi tovarlarning tan narxi va toifalar kesimidagi jamlanmasini Excel (.xls) qilib saqlash.
        /// </summary>
        public static bool ExportWarehouseCostReport(DatabaseContext db, CurrencyService currencyService)
        {
            try
            {
                var saveDialog = new SaveFileDialog
                {
                    Filter = "Excel file (*.xls)|*.xls|All files (*.*)|*.*",
                    FileName = $"LinePOS_Inventory_Cost_{DateTime.Now:yyyyMMdd_HHmm}.xls",
                    Title = "Save inventory cost report to Excel"
                };

                if (saveDialog.ShowDialog() != true)
                {
                    return false;
                }

                var filePath = saveDialog.FileName;
                var uzCulture = new System.Globalization.CultureInfo("uz-UZ");
                uzCulture.NumberFormat.NumberGroupSeparator = " ";

                double usdRate = currencyService != null ? currencyService.GetCachedUsdRate() : CurrencyService.DEFAULT_USD_RATE;
                if (usdRate <= 0) usdRate = CurrencyService.DEFAULT_USD_RATE;

                var allProducts = db.GetAllProducts(includeDeleted: false);
                var warehouses = db.GetWarehouses(includeDeleted: false);
                var allStocks = db.GetAllProductStocks();

                var whStockMap = new Dictionary<(string whGuid, string prodGuid), double>();
                foreach (var s in allStocks)
                {
                    whStockMap[(s.WarehouseGuid, s.ProductGuid)] = s.Quantity;
                }

                double GetProductCostInUzs(Product p)
                {
                    if (string.Equals(p.CostCurrency, "USD", StringComparison.OrdinalIgnoreCase))
                    {
                        return p.CostPrice * usdRate;
                    }
                    return p.CostPrice;
                }

                // Umumiy jamlanma (Barcha omborlar)
                double totalInventoryCostUzs = 0;
                double totalStockQty = 0;
                int totalDistinctProducts = allProducts.Count;

                // Kategoriya bo'yicha guruhlash (Barcha omborlar)
                var globalCatStats = new Dictionary<string, (int productCount, double totalQty, double totalCost)>(StringComparer.OrdinalIgnoreCase);

                foreach (var p in allProducts)
                {
                    var cat = string.IsNullOrWhiteSpace(p.Category) ? "Other" : p.Category.Trim();
                    if (cat.Equals("All", StringComparison.OrdinalIgnoreCase))
                    {
                        cat = "Uncategorized";
                    }

                    double qty = p.StockQuantity;
                    double costPerUnit = GetProductCostInUzs(p);
                    double totalCost = qty * costPerUnit;

                    totalInventoryCostUzs += totalCost;
                    totalStockQty += qty;

                    if (!globalCatStats.ContainsKey(cat))
                    {
                        globalCatStats[cat] = (0, 0, 0);
                    }
                    var cur = globalCatStats[cat];
                    globalCatStats[cat] = (cur.productCount + 1, cur.totalQty + qty, cur.totalCost + totalCost);
                }

                // Har bir ombor uchun hisob-kitoblar
                var whStats = new List<(Warehouse wh, int productCount, double totalQty, double totalCost, List<(string cat, int pCount, double qty, double cost)> catList)>();

                foreach (var wh in warehouses)
                {
                    int whPCount = 0;
                    double whTotalQty = 0;
                    double whTotalCost = 0;
                    var whCatMap = new Dictionary<string, (int pCount, double qty, double cost)>(StringComparer.OrdinalIgnoreCase);

                    foreach (var p in allProducts)
                    {
                        double qty = 0;
                        if (whStockMap.TryGetValue((wh.Guid, p.Guid), out var sQty))
                        {
                            qty = sQty;
                        }
                        else if (!string.IsNullOrWhiteSpace(p.WarehouseGuid) && p.WarehouseGuid == wh.Guid)
                        {
                            qty = p.StockQuantity;
                        }
                        else if (warehouses.Count == 1)
                        {
                            qty = p.StockQuantity;
                        }

                        if (qty != 0)
                        {
                            var cat = string.IsNullOrWhiteSpace(p.Category) ? "Other" : p.Category.Trim();
                            if (cat.Equals("All", StringComparison.OrdinalIgnoreCase))
                            {
                                cat = "Uncategorized";
                            }

                            double costPerUnit = GetProductCostInUzs(p);
                            double costVal = qty * costPerUnit;

                            whPCount++;
                            whTotalQty += qty;
                            whTotalCost += costVal;

                            if (!whCatMap.ContainsKey(cat))
                            {
                                whCatMap[cat] = (0, 0, 0);
                            }
                            var cur = whCatMap[cat];
                            whCatMap[cat] = (cur.pCount + 1, cur.qty + qty, cur.cost + costVal);
                        }
                    }

                    var sortedWhCats = whCatMap.Select(kv => (cat: kv.Key, pCount: kv.Value.pCount, qty: kv.Value.qty, cost: kv.Value.cost))
                                               .OrderByDescending(x => x.cost)
                                               .ToList();

                    whStats.Add((wh, whPCount, whTotalQty, whTotalCost, sortedWhCats));
                }

                var sortedGlobalCats = globalCatStats.Select(kv => (cat: kv.Key, pCount: kv.Value.productCount, qty: kv.Value.totalQty, cost: kv.Value.totalCost))
                                                     .OrderByDescending(x => x.cost)
                                                     .ToList();

                var html = new StringBuilder();
                html.Append(@"<html xmlns:o=""urn:schemas-microsoft-com:office:office"" xmlns:x=""urn:schemas-microsoft-com:office:excel"" xmlns=""http://www.w3.org/TR/REC-html40"">
<head>
    <meta http-equiv=""Content-Type"" content=""text/html; charset=UTF-8"">
    <!--[if gte mso 9]>
    <xml>
    <x:ExcelWorkbook>
    <x:ExcelWorksheets>
    <x:ExcelWorksheet>
    <x:Name>Inventory Cost</x:Name>
    <x:WorksheetOptions><x:DisplayGridlines/></x:WorksheetOptions>
    </x:ExcelWorksheet>
    </x:ExcelWorksheets>
    </x:ExcelWorkbook>
    </xml>
    <![endif]-->
    <style>
        body { font-family: Calibri, Arial, sans-serif; }
        .title { font-size: 16pt; font-weight: bold; color: #073B4C; }
        .meta { font-size: 10.5pt; color: #334155; }
        .section-title { font-size: 12pt; font-weight: bold; color: #0B6477; background-color: #F0FDFA; border: 1px solid #99F6E4; padding: 6px 10px; }
        .header { background-color: #0B6477; color: #FFFFFF; font-weight: bold; text-align: center; border: 1px solid #000000; }
        .header-blue { background-color: #0284C7; color: #FFFFFF; font-weight: bold; text-align: center; border: 1px solid #000000; }
        .header-sub { background-color: #0F766E; color: #FFFFFF; font-weight: bold; text-align: center; border: 1px solid #000000; }
        .kpi-title { font-weight: bold; background-color: #F1F5F9; border: 1px solid #CBD5E1; }
        .kpi-val { font-weight: bold; border: 1px solid #CBD5E1; color: #0F172A; }
        .kpi-val-highlight { font-weight: bold; border: 1px solid #CBD5E1; color: #059669; font-size: 11pt; }
        td { padding: 6px 10px; border: 1px solid #CBD5E1; }
        .num { text-align: right; }
        .center { text-align: center; }
        .bold { font-weight: bold; }
        .total-row { background-color: #F8FAFC; font-weight: bold; border-top: 2px solid #0B6477; }
    </style>
</head>
<body>
    <table>");

                int excelRow = 0;

                // Sarlavha qatorlari
                excelRow++;
                html.Append($@"
        <tr>
            <td colspan=""6"" class=""title"" style=""border:none;"">LINEPOS - INVENTORY COST BY WAREHOUSE AND CATEGORY</td>
        </tr>");

                excelRow++;
                html.Append($@"
        <tr>
            <td colspan=""6"" class=""meta"" style=""border:none;""><b>Report date:</b> {DateTime.Now:d MMM yyyy HH:mm} | <b>Currency:</b> {StoreCurrency.Current.Code}</td>
        </tr>");

                excelRow++;
                html.Append(@"<tr><td colspan=""6"" style=""border:none;""></td></tr>");

                // Asosiy KPI Kartochkasi
                excelRow++;
                html.Append(@"
        <tr>
            <td colspan=""3"" class=""kpi-title"">INVENTORY SUMMARY</td>
            <td colspan=""3"" class=""kpi-title"">VALUE</td>
        </tr>");

                excelRow++;
                html.Append($@"
        <tr>
            <td colspan=""3"">Distinct products:</td>
            <td colspan=""3"" class=""kpi-val"">{totalDistinctProducts:N0}</td>
        </tr>");

                excelRow++;
                html.Append($@"
        <tr>
            <td colspan=""3"">Total units in stock (all warehouses):</td>
            <td colspan=""3"" class=""kpi-val"">{totalStockQty:#,0.##}</td>
        </tr>");

                excelRow++;
                html.Append($@"
        <tr>
            <td colspan=""3"">TOTAL INVENTORY VALUE AT COST:</td>
            <td colspan=""3"" class=""kpi-val-highlight"">{Cur.F(totalInventoryCostUzs)}</td>
        </tr>");

                excelRow++;
                html.Append(@"<tr><td colspan=""6"" style=""border:none;""></td></tr>");

                // JADVAL 1: OMBORLAR BO'YICHA TAN NARXI JAMLANMASI
                excelRow++;
                html.Append(@"
        <tr>
            <td colspan=""6"" class=""section-title"">1. COST BY WAREHOUSE</td>
        </tr>");

                excelRow++;
                html.Append(@"
        <tr>
            <td class=""header"" style=""width: 50px;"">№</td>
            <td class=""header"" style=""width: 250px;"">Warehouse</td>
            <td class=""header"" style=""width: 140px;"">Products</td>
            <td class=""header"" style=""width: 150px;"">Units in stock</td>
            <td class=""header"" style=""width: 180px;"">Value at cost</td>
            <td class=""header"" style=""width: 120px;"">Share (%)</td>
        </tr>");

                int whStartRow = excelRow + 1;
                for (int i = 0; i < whStats.Count; i++)
                {
                    excelRow++;
                    var item = whStats[i];
                    double share = totalInventoryCostUzs > 0 ? (item.totalCost / totalInventoryCostUzs * 100.0) : 0;
                    var escapedWhName = System.Security.SecurityElement.Escape(item.wh.Name + (item.wh.IsPrimary ? " (main)" : string.Empty));
                    int totalRowTarget = whStartRow + whStats.Count;

                    html.Append($@"
        <tr>
            <td class=""center"">{i + 1}</td>
            <td class=""bold"">{escapedWhName}</td>
            <td class=""num"" x:num=""{item.productCount}"">{item.productCount:N0}</td>
            <td class=""num"" x:num=""{item.totalQty}"">{item.totalQty:#,0.##}</td>
            <td class=""num"" x:num=""{item.totalCost}"">{Cur.N(item.totalCost)}</td>
            <td class=""num"" x:num=""{share / 100.0}"" x:fmla=""=IF($E${totalRowTarget}&gt;0, E{excelRow}/$E${totalRowTarget}, 0)"" style=""mso-number-format:'0.0%';"">{share:F1}%</td>
        </tr>");
                }
                int whEndRow = excelRow;

                // Omborlar Jami qatori
                excelRow++;
                html.Append($@"
        <tr class=""total-row"">
            <td colspan=""2"" class=""bold"" style=""text-align: right; padding-right: 15px;"">Total:</td>
            <td class=""num"" x:num=""{totalDistinctProducts}"" x:fmla=""=SUM(C{whStartRow}:C{whEndRow})"">{totalDistinctProducts:N0}</td>
            <td class=""num"" x:num=""{totalStockQty}"" x:fmla=""=SUM(D{whStartRow}:D{whEndRow})"">{totalStockQty:#,0.##}</td>
            <td class=""num"" x:num=""{totalInventoryCostUzs}"" x:fmla=""=SUM(E{whStartRow}:E{whEndRow})"">{Cur.N(totalInventoryCostUzs)}</td>
            <td class=""num"" style=""mso-number-format:'0.0%';"">100.0%</td>
        </tr>");

                excelRow++;
                html.Append(@"<tr><td colspan=""6"" style=""border:none;""></td></tr>");

                // JADVAL 2: BARCHA OMBORLAR BO'YICHA KATEGORIYALAR KESIMIDA
                excelRow++;
                html.Append(@"
        <tr>
            <td colspan=""6"" class=""section-title"">2. COST BY CATEGORY (ALL WAREHOUSES)</td>
        </tr>");

                excelRow++;
                html.Append(@"
        <tr>
            <td class=""header-blue"" style=""width: 50px;"">№</td>
            <td class=""header-blue"" style=""width: 250px;"">Category</td>
            <td class=""header-blue"" style=""width: 140px;"">Products</td>
            <td class=""header-blue"" style=""width: 150px;"">Units in stock</td>
            <td class=""header-blue"" style=""width: 180px;"">Value at cost</td>
            <td class=""header-blue"" style=""width: 120px;"">Share (%)</td>
        </tr>");

                int catStartRow = excelRow + 1;
                for (int i = 0; i < sortedGlobalCats.Count; i++)
                {
                    excelRow++;
                    var c = sortedGlobalCats[i];
                    double share = totalInventoryCostUzs > 0 ? (c.cost / totalInventoryCostUzs * 100.0) : 0;
                    var escapedCat = System.Security.SecurityElement.Escape(c.cat);
                    int totalCatRowTarget = catStartRow + sortedGlobalCats.Count;

                    html.Append($@"
        <tr>
            <td class=""center"">{i + 1}</td>
            <td class=""bold"">{escapedCat}</td>
            <td class=""num"" x:num=""{c.pCount}"">{c.pCount:N0}</td>
            <td class=""num"" x:num=""{c.qty}"">{c.qty:#,0.##}</td>
            <td class=""num"" x:num=""{c.cost}"">{Cur.N(c.cost)}</td>
            <td class=""num"" x:num=""{share / 100.0}"" x:fmla=""=IF($E${totalCatRowTarget}&gt;0, E{excelRow}/$E${totalCatRowTarget}, 0)"" style=""mso-number-format:'0.0%';"">{share:F1}%</td>
        </tr>");
                }
                int catEndRow = excelRow;

                // Kategoriyalar Jami qatori
                excelRow++;
                html.Append($@"
        <tr class=""total-row"">
            <td colspan=""2"" class=""bold"" style=""text-align: right; padding-right: 15px;"">Total:</td>
            <td class=""num"" x:num=""{totalDistinctProducts}"" x:fmla=""=SUM(C{catStartRow}:C{catEndRow})"">{totalDistinctProducts:N0}</td>
            <td class=""num"" x:num=""{totalStockQty}"" x:fmla=""=SUM(D{catStartRow}:D{catEndRow})"">{totalStockQty:#,0.##}</td>
            <td class=""num"" x:num=""{totalInventoryCostUzs}"" x:fmla=""=SUM(E{catStartRow}:E{catEndRow})"">{Cur.N(totalInventoryCostUzs)}</td>
            <td class=""num"" style=""mso-number-format:'0.0%';"">100.0%</td>
        </tr>");

                // JADVAL 3+: HAR BIR OMBOR UCHUN ALOHIDA TOIFALAR KESIMI (agar omborlar mavjud bo'lsa)
                if (warehouses.Count > 1)
                {
                    int whIdx = 0;
                    foreach (var ws in whStats)
                    {
                        whIdx++;
                        excelRow++;
                        html.Append(@"<tr><td colspan=""6"" style=""border:none;""></td></tr>");

                        excelRow++;
                        var escapedWhTitle = System.Security.SecurityElement.Escape(ws.wh.Name);
                        html.Append($@"
        <tr>
            <td colspan=""6"" class=""section-title"" style=""background-color: #F8FAFC; border: 1px solid #CBD5E1; color: #0F172A;"">3.{whIdx}. {escapedWhTitle.ToUpperInvariant()} - BY CATEGORY</td>
        </tr>");

                        excelRow++;
                        html.Append(@"
        <tr>
            <td class=""header-sub"" style=""width: 50px;"">№</td>
            <td class=""header-sub"" style=""width: 250px;"">Category</td>
            <td class=""header-sub"" style=""width: 140px;"">Products</td>
            <td class=""header-sub"" style=""width: 150px;"">Units in stock</td>
            <td class=""header-sub"" style=""width: 180px;"">Value at cost</td>
            <td class=""header-sub"" style=""width: 120px;"">Share (%)</td>
        </tr>");

                        int subStartRow = excelRow + 1;
                        for (int k = 0; k < ws.catList.Count; k++)
                        {
                            excelRow++;
                            var c = ws.catList[k];
                            double share = ws.totalCost > 0 ? (c.cost / ws.totalCost * 100.0) : 0;
                            var escapedCat = System.Security.SecurityElement.Escape(c.cat);
                            int subTotalRowTarget = subStartRow + ws.catList.Count;

                            html.Append($@"
        <tr>
            <td class=""center"">{k + 1}</td>
            <td class=""bold"">{escapedCat}</td>
            <td class=""num"" x:num=""{c.pCount}"">{c.pCount:N0}</td>
            <td class=""num"" x:num=""{c.qty}"">{c.qty:#,0.##}</td>
            <td class=""num"" x:num=""{c.cost}"">{Cur.N(c.cost)}</td>
            <td class=""num"" x:num=""{share / 100.0}"" x:fmla=""=IF($E${subTotalRowTarget}&gt;0, E{excelRow}/$E${subTotalRowTarget}, 0)"" style=""mso-number-format:'0.0%';"">{share:F1}%</td>
        </tr>");
                        }
                        int subEndRow = excelRow;

                        excelRow++;
                        html.Append($@"
        <tr class=""total-row"">
            <td colspan=""2"" class=""bold"" style=""text-align: right; padding-right: 15px;"">Total:</td>
            <td class=""num"" x:num=""{ws.productCount}"" x:fmla=""=SUM(C{subStartRow}:C{subEndRow})"">{ws.productCount:N0}</td>
            <td class=""num"" x:num=""{ws.totalQty}"" x:fmla=""=SUM(D{subStartRow}:D{subEndRow})"">{ws.totalQty:#,0.##}</td>
            <td class=""num"" x:num=""{ws.totalCost}"" x:fmla=""=SUM(E{subStartRow}:E{subEndRow})"">{Cur.N(ws.totalCost)}</td>
            <td class=""num"" style=""mso-number-format:'0.0%';"">100.0%</td>
        </tr>");
                    }
                }

                html.Append(@"
    </table>
</body>
</html>");

                File.WriteAllText(filePath, html.ToString(), Encoding.UTF8);

                var result = MessageBox.Show(
                    $"Inventory cost report saved!\n\nLocation:\n{filePath}\n\nOpen it in Excel now?",
                    "Excel export",
                    MessageBoxButton.YesNo,
                    MessageBoxImage.Information);

                if (result == MessageBoxResult.Yes)
                {
                    Process.Start(new ProcessStartInfo(filePath) { UseShellExecute = true });
                }

                return true;
            }
            catch (Exception ex)
            {
                MessageBox.Show($"Inventory cost export failed:\n{ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
                return false;
            }
        }

    }
}