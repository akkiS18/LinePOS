using PosElectro.Desktop;
using PosElectro.Desktop.Services;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    /// <summary>LinePOS: typed-number parsing, currency precision and the tax-inclusive breakdown.</summary>
    public class StoreMoneyTests
    {
        [Theory]
        [InlineData("8.99", "8.99")]
        [InlineData("8,99", "8.99")]
        [InlineData("1,250", "1250")]
        [InlineData("1,250.50", "1250.50")]
        [InlineData("1 250", "1250")]
        [InlineData("1,234,567", "1234567")]
        [InlineData("", "")]
        [InlineData(null, "")]
        public void Clean_normalises_typed_amounts(string? input, string expected)
        {
            Assert.Equal(expected, Cur.Clean(input));
        }

        [Fact]
        public void Usd_amounts_keep_cents()
        {
            var usd = StoreCurrency.Find("USD")!;
            Assert.Equal("$1,234.50", StoreCurrency.FormatMoney(1234.5, usd));
            Assert.Equal("−$3.10", StoreCurrency.FormatMoney(-3.1, usd));
        }

        [Fact]
        public void Zero_decimal_currency_has_no_cents()
        {
            var jpy = StoreCurrency.Find("JPY")!;
            Assert.Equal(0, jpy.Decimals);
            Assert.DoesNotContain(".", StoreCurrency.FormatMoney(1234.4, jpy));
        }

        [Theory]
        [InlineData(20.47, 8.25, 1.56)]
        [InlineData(120.00, 20, 20.00)]
        [InlineData(10.00, 0, 0)]
        public void Included_tax_is_taken_out_of_the_gross_total(double gross, double rate, double expectedTax)
        {
            var profile = new StoreProfile();
            profile.Save("Test shop", "", "VAT", rate);
            Assert.Equal(expectedTax, profile.IncludedTax(gross), 2);
        }
    }
}
