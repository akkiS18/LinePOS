using System;
using System.Collections.Generic;
using System.Linq;

namespace PosElectro.Desktop.Models
{
    public class Sale
    {
        public long Id { get; set; }
        public string Guid { get; set; } = System.Guid.NewGuid().ToString();
        public string ReceiptNumber => (PaymentType == PaymentType.RETURN ? "RT-" : PaymentType == PaymentType.RETURN_REVERSAL ? "RV-" : "LP-") + Guid.Replace("-", "").ToUpperInvariant();
        public string OriginalReceiptNumber { get; set; } = string.Empty;
        public double UsdRate { get; set; }
        public double TotalAmount { get; set; }
        public double TotalCost { get; set; }
        public PaymentType PaymentType { get; set; } = PaymentType.CASH;
        public double CashAmount { get; set; }
        public double CardAmount { get; set; }
        public double TaxAmount { get; set; }
        public double TaxRate { get; set; } = 1.8;
        public long CreatedAt { get; set; } = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        public long UserId { get; set; } = 1L;
        public bool IsSynced { get; set; } = false;

        public List<SaleItem> Items { get; set; } = new();
        public string ItemsSummary => Items != null && Items.Count > 0
            ? string.Join(", ", Items.Select(i => i.ProductName))
            : string.Empty;

        public DateTime CreatedDateTime => DateTimeOffset.FromUnixTimeMilliseconds(CreatedAt).LocalDateTime;
        public double? RecognisedProfit { get; set; }
        public double NetProfit => RecognisedProfit ?? (PaymentType == PaymentType.DEBT && TotalAmount > 0
            ? Math.Round((TotalAmount-TotalCost)*Math.Clamp((CashAmount+CardAmount)/TotalAmount,0,1),2,MidpointRounding.AwayFromZero)-TaxAmount
            : TotalAmount-TaxAmount-TotalCost);
        public double Profit => NetProfit;
        public bool IsProfitNegative => Profit < 0;
        public string ProfitDisplay => Profit < 0
            ? $"{Cur.F(Profit)}"
            : $"+{Cur.F(Profit)}";
        public string PaymentTypeDisplay => PaymentType switch
        {
            PaymentType.CASH => "Cash",
            PaymentType.CARD => "Card",
            PaymentType.SPLIT => $"Split (cash {Cur.N(CashAmount)} / card {Cur.N(CardAmount)})",
            PaymentType.DEBT => "Credit",
            PaymentType.RETURN => "Return",
            PaymentType.RETURN_REVERSAL => "Void return",
            PaymentType.BRAK => "⚠️ Write-off",
            _ => PaymentType.ToString()
        };
    }

    public class SaleItem
    {
        public string Guid { get; set; } = string.Empty;
        public long Id { get; set; }
        public long SaleId { get; set; }
        public string SaleGuid { get; set; } = string.Empty;
        public long ProductId { get; set; }
        public string ProductGuid { get; set; } = string.Empty;
        public string ProductName { get; set; } = string.Empty;
        public string CategoryAtSale { get; set; } = string.Empty;
        public string UnitAtSale { get; set; } = string.Empty;
        public double Quantity { get; set; }
        public double PriceAtSale { get; set; }
        public double CostAtSale { get; set; }
        public string CostCurrency { get; set; } = "UZS";
        public string WarehouseGuid { get; set; } = string.Empty;
        public string WarehouseName { get; set; } = string.Empty;

        public double TotalPrice => Quantity * PriceAtSale;
        public string CostDisplay => CostCurrency == "USD" ? $"${CostAtSale:N2}" : $"{Cur.F(CostAtSale)}";
    }
}
