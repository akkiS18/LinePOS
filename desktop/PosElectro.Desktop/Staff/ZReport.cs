using System;
using System.Collections.Generic;
using PosElectro.Desktop.Services;

namespace PosElectro.Desktop.Staff;

/// <summary>Z-report (end of shift) as 32-character lines for a 58 mm receipt printer and the on-screen preview.</summary>
public static class ZReport
{
    public const int Width = 32;

    public static List<string> BuildLines(ShiftSummary s)
    {
        var sh = s.Shift;
        var lines = new List<string>
        {
            sh.IsOpen ? "X-REPORT" : "Z-REPORT",
            sh.IsOpen ? "(shift still open)" : "(end of shift)",
            Rule(),
            Fit(StoreProfile.Current.HeaderName),
            $"Shift #{sh.Number}",
            $"Opened: {Local(sh.OpenedAt)}",
        };
        if (!string.IsNullOrWhiteSpace(sh.OpenedByName)) lines.Add(Fit("  by " + sh.OpenedByName));
        lines.Add($"{(sh.IsOpen ? "Until" : "Closed")}: {Local(s.PeriodEnd)}");
        if (!sh.IsOpen && !string.IsNullOrWhiteSpace(sh.ClosedByName)) lines.Add(Fit("  by " + sh.ClosedByName));

        lines.Add(Rule());
        lines.Add("SALES");
        lines.Add(Row("Receipts", s.SalesCount.ToString()));
        lines.Add(Row("Gross sales", Cur.N(s.GrossSales)));
        lines.Add(Row("  Cash", Cur.N(s.CashSales)));
        lines.Add(Row("  Card", Cur.N(s.CardSales)));
        if (s.CreditSales > 0) lines.Add(Row("  On credit", Cur.N(s.CreditSales)));
        if (s.CashRefunds != 0 || s.CardRefunds != 0)
        {
            lines.Add(Row("Returns cash", "-" + Cur.N(s.CashRefunds)));
            lines.Add(Row("Returns card", "-" + Cur.N(s.CardRefunds)));
        }
        lines.Add(Row("Net sales", Cur.N(s.NetSales)));
        var tax = StoreProfile.Current;
        if (tax.HasTax) lines.Add(Row(tax.TaxLabel, Cur.N(tax.IncludedTax(s.NetSales))));

        if (s.CreditPaymentsCash != 0 || s.CreditPaymentsCard != 0)
        {
            lines.Add(Rule());
            lines.Add("CREDIT PAYMENTS RECEIVED");
            lines.Add(Row("  Cash", Cur.N(s.CreditPaymentsCash)));
            lines.Add(Row("  Card", Cur.N(s.CreditPaymentsCard)));
        }

        lines.Add(Rule());
        lines.Add("CASH DRAWER");
        lines.Add(Row("Opening cash", Cur.N(sh.OpeningCash)));
        lines.Add(Row("+ Cash sales", Cur.N(s.CashSales)));
        if (s.CashRefunds != 0) lines.Add(Row("- Cash returns", Cur.N(s.CashRefunds)));
        if (s.CreditPaymentsCash != 0) lines.Add(Row("+ Credit payments", Cur.N(s.CreditPaymentsCash)));
        if (s.PayIns != 0) lines.Add(Row("+ Paid in", Cur.N(s.PayIns)));
        if (s.PayOuts != 0) lines.Add(Row("- Paid out", Cur.N(s.PayOuts)));
        lines.Add(Row("Expected", Cur.N(sh.ExpectedCash ?? s.ExpectedCash)));
        if (sh.CountedCash.HasValue)
        {
            lines.Add(Row("Counted", Cur.N(sh.CountedCash.Value)));
            var diff = sh.Difference ?? 0;
            lines.Add(Row(diff > 0 ? "Over" : diff < 0 ? "Short" : "Difference", (diff > 0 ? "+" : diff < 0 ? "-" : "") + Cur.N(Math.Abs(diff))));
        }

        if (s.Movements.Count > 0)
        {
            lines.Add(Rule());
            lines.Add("PAID IN / OUT");
            foreach (var m in s.Movements)
            {
                lines.Add(Row($"{Local(m.CreatedAt, "HH:mm")} {(m.IsPayIn ? "In" : "Out")}", (m.IsPayIn ? "+" : "-") + Cur.N(m.Amount)));
                if (!string.IsNullOrWhiteSpace(m.Reason)) lines.Add(Fit("  " + m.Reason));
            }
        }

        if (!string.IsNullOrWhiteSpace(sh.Note))
        {
            lines.Add(Rule());
            foreach (var part in Services.PrinterService.SplitIntoLines("Note: " + sh.Note, Width)) lines.Add(part);
        }

        lines.Add(Rule());
        lines.Add($"Printed {DateTime.Now:d MMM yyyy HH:mm}");
        return lines;
    }

    public static string BuildText(ShiftSummary s) => string.Join(Environment.NewLine, BuildLines(s));

    private static string Local(long ms, string fmt = "d MMM yyyy HH:mm") => DateTimeOffset.FromUnixTimeMilliseconds(ms).LocalDateTime.ToString(fmt);
    private static string Rule() => new('-', Width);

    private static string Fit(string? text, int max = Width)
    {
        text = (text ?? string.Empty).TrimEnd(); // keep the indent of sub-rows
        return text.Length <= max ? text : text[..(max - 1)] + ".";
    }

    /// <summary>Label on the left, amount on the right, 32 characters.</summary>
    public static string Row(string label, string value)
    {
        int room = Width - value.Length - 1;
        if (room < 4) return Fit(label) + Environment.NewLine + value.PadLeft(Width);
        return Fit(label, room).PadRight(room) + " " + value;
    }
}
