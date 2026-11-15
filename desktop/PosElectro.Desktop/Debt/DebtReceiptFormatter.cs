using System;
using System.Text;
using PosElectro.Desktop.Models;

namespace PosElectro.Desktop.Debt;

public static class DebtReceiptFormatter
{
    private static string Center(string text, int width = 32)
    {
        text = (text ?? string.Empty).Trim();
        if (text.Length >= width) return text.Substring(0, width);
        return new string(' ', (width - text.Length) / 2) + text;
    }

    public static string BuildReceiptText(Sale sale)
    {
        var sb = new StringBuilder();
        var profile = Services.StoreProfile.Current;
        sb.AppendLine(Center(profile.HeaderName));
        sb.AppendLine(Center(string.IsNullOrWhiteSpace(profile.Address) ? "Thank you!" : profile.Address));
        sb.AppendLine("--------------------------------");
        sb.AppendLine($"Receipt: #{sale.ReceiptNumber}");
        if (!string.IsNullOrEmpty(sale.OriginalReceiptNumber)) sb.AppendLine($"Original receipt: {sale.OriginalReceiptNumber}");
        sb.AppendLine($"Date: {sale.CreatedDateTime:d MMM yyyy HH:mm}");
        sb.AppendLine($"Payment: {sale.PaymentTypeDisplay}");
        sb.AppendLine("--------------------------------");
        sb.AppendLine("Item               Qty      Total");
        sb.AppendLine("--------------------------------");

        foreach (var item in sale.Items)
        {
            string name = item.ProductName;
            if (name.Length > 30) name = name.Substring(0, 27) + "...";
            sb.AppendLine(name);

            string qtyStr = $"{item.Quantity:0.##}";
            string totalStr = Cur.N(item.TotalPrice);
            string lineLeft = $"  {Cur.N(item.PriceAtSale)} x {qtyStr}";
            string lineRight = totalStr;

            int space = 32 - lineLeft.Length - lineRight.Length;
            if (space < 1) space = 1;
            sb.AppendLine(lineLeft + new string(' ', space) + lineRight);
        }

        sb.AppendLine("--------------------------------");
        string totalTitle = "TOTAL:";
        string totalVal = $"{Cur.F(sale.TotalAmount)}";
        int totalSpace = 32 - totalTitle.Length - totalVal.Length;
        if (totalSpace < 1) totalSpace = 1;
        sb.AppendLine(totalTitle + new string(' ', totalSpace) + totalVal);

        if (sale.PaymentType == PaymentType.SPLIT)
        {
            sb.AppendLine($"  Cash:  {Cur.F(sale.CashAmount)}");
            sb.AppendLine($"  Card:  {Cur.F(sale.CardAmount)}");
        }
        else if (sale.PaymentType == PaymentType.DEBT)
        {
            double debt = Math.Max(0, sale.TotalAmount - sale.CashAmount - sale.CardAmount);
            if (sale.CashAmount > 0) sb.AppendLine($"  Deposit (cash):   {Cur.F(sale.CashAmount)}");
            if (sale.CardAmount > 0) sb.AppendLine($"  Deposit (card):   {Cur.F(sale.CardAmount)}");
            sb.AppendLine($"  On account:       {Cur.F(debt)}");
        }

        sb.AppendLine("--------------------------------");
        sb.AppendLine("  Thank you for your purchase!  ");
        sb.AppendLine("       Please come again!       ");
        return sb.ToString();
    }

    public static string BuildCustomerStatementText(DebtCustomerDetailDto customer)
    {
        var sb = new StringBuilder();
        sb.AppendLine(Center(Services.StoreProfile.Current.HeaderName));
        sb.AppendLine(Center("CUSTOMER STATEMENT"));
        sb.AppendLine("--------------------------------");
        sb.AppendLine($"Customer: {customer.Customer.Name}");
        if (!string.IsNullOrWhiteSpace(customer.Customer.Phone)) sb.AppendLine($"Tel: {customer.Customer.Phone}");
        sb.AppendLine($"Date: {DateTime.Now:d MMM yyyy HH:mm}");
        sb.AppendLine("--------------------------------");
        sb.AppendLine("CREDIT RECEIPTS:");
        foreach (var acc in customer.Accounts)
        {
            string status = acc.BalanceMinor <= 0 ? "Settled" : $"{Cur.F(acc.BalanceUz)} owed";
            sb.AppendLine($"Receipt: {acc.ReceiptNumber} ({acc.CreatedAtDisplay})");
            sb.AppendLine($"  Original: {Cur.F(acc.OriginalDebtUz)} | {status}");
        }
        sb.AppendLine("--------------------------------");
        sb.AppendLine("PAYMENTS AND ACTIVITY:");
        foreach (var ev in customer.Events)
        {
            sb.AppendLine($"{ev.OccurredAtDisplay} • {ev.KindDisplay}");
            sb.AppendLine($"  Amount: {Cur.F(ev.AmountUz)} (cash {Cur.N(ev.CashUz)} / card {Cur.N(ev.CardUz)})");
        }
        sb.AppendLine("--------------------------------");
        string balTitle = "BALANCE:";
        double balUz = customer.BalanceMinor / 100.0;
        string balVal = customer.BalanceMinor > 0
            ? $"{Cur.F(balUz)}"
            : customer.BalanceMinor < 0
                ? $"+{Cur.F(Math.Abs(balUz))} (in credit)"
                : $"{Cur.F(0)}";
        int space = 32 - balTitle.Length - balVal.Length;
        if (space < 1) space = 1;
        sb.AppendLine(balTitle + new string(' ', space) + balVal);
        sb.AppendLine("--------------------------------");
        sb.AppendLine("     Thank you for your payment!");
        return sb.ToString();
    }
}
