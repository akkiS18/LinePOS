using System;
using System.IO;
using System.Linq;
using Microsoft.Data.Sqlite;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Models;
using PosElectro.Desktop.Staff;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    /// <summary>Staff PINs and roles, shift cash count and the Z-report.</summary>
    public sealed class StaffAndShiftTests : IDisposable
    {
        private readonly string _dir = Path.Combine(Path.GetTempPath(), "linepos-staff-" + Guid.NewGuid().ToString("N"));
        private readonly DatabaseContext _db;
        private readonly StaffStore _store;

        public StaffAndShiftTests()
        {
            Directory.CreateDirectory(_dir);
            _db = new DatabaseContext(Path.Combine(_dir, "t.db"));
            _store = new StaffStore(_db.DatabaseFilePath);
        }

        public void Dispose()
        {
            SqliteConnection.ClearAllPools();
            try { Directory.Delete(_dir, true); } catch { }
        }

        private StaffMember Add(string name, StaffRole role, string pin)
        {
            Assert.Null(_store.Save(null, name, role, pin));
            return _store.GetStaff().Single(s => s.Name == name);
        }

        [Fact]
        public void Pin_signs_in_the_right_person_and_must_be_unique()
        {
            Add("Ann", StaffRole.Owner, "1111");
            Add("Bob", StaffRole.Cashier, "2222");

            Assert.Equal("Bob", _store.FindByPin("2222")!.Name);
            Assert.Null(_store.FindByPin("9999"));
            Assert.Null(_store.FindByPin("12a4"));
            Assert.NotNull(_store.Save(null, "Cat", StaffRole.Cashier, "1111")); // taken by Ann
            Assert.NotNull(_store.Save(null, "Dan", StaffRole.Cashier, "123"));  // too short
        }

        [Fact]
        public void Inactive_person_cannot_sign_in()
        {
            Add("Ann", StaffRole.Owner, "1111");
            var bob = Add("Bob", StaffRole.Cashier, "2222");
            Assert.Null(_store.Save(bob.Guid, "Bob", StaffRole.Cashier, null, isActive: false));
            Assert.Null(_store.FindByPin("2222"));
        }

        [Fact]
        public void Last_owner_cannot_be_demoted_or_deactivated()
        {
            var ann = Add("Ann", StaffRole.Owner, "1111");
            Assert.NotNull(_store.Save(ann.Guid, "Ann", StaffRole.Manager, null));
            Assert.NotNull(_store.Save(ann.Guid, "Ann", StaffRole.Owner, null, isActive: false));

            Add("Zed", StaffRole.Owner, "3333");
            Assert.Null(_store.Save(ann.Guid, "Ann", StaffRole.Manager, null));
            Assert.Equal(1, _store.ActiveOwnerCount());
        }

        [Fact]
        public void Keeping_the_pin_on_edit_still_signs_in()
        {
            var ann = Add("Ann", StaffRole.Owner, "1111");
            Assert.Null(_store.Save(ann.Guid, "Ann B.", StaffRole.Owner, null));
            Assert.Equal("Ann B.", _store.FindByPin("1111")!.Name);
        }

        private Sale Sale(long at, double total, double cash, double card, PaymentType type)
        {
            var s = new Sale
            {
                PaymentType = type, TotalAmount = total, TotalCost = total / 2, CashAmount = cash, CardAmount = card, CreatedAt = at,
                Items = { new SaleItem { ProductGuid = Guid.NewGuid().ToString(), ProductName = "Item", Quantity = 1, PriceAtSale = total, CostAtSale = total / 2, CostCurrency = "USD" } }
            };
            _db.InsertSale(s, deductStock: false);
            return s;
        }

        private void CashReturn(long at, double cash, double card)
        {
            using var c = new SqliteConnection("Data Source=" + _db.DatabaseFilePath);
            c.Open();
            using var cmd = c.CreateCommand();
            cmd.CommandText = @"INSERT INTO returns(guid,sale_guid,created_at,operator_guid,reason,status,cash_refund,card_refund,fee_reversal,request_guid,authority_guid,request_hash,result_json)
VALUES(@g,'s',@at,'op','r','confirmed',@cash,@card,0,@g,'a','h','{}')";
            cmd.Parameters.AddWithValue("@g", Guid.NewGuid().ToString());
            cmd.Parameters.AddWithValue("@at", at);
            cmd.Parameters.AddWithValue("@cash", cash);
            cmd.Parameters.AddWithValue("@card", card);
            cmd.ExecuteNonQuery();
        }

        [Fact]
        public void Expected_cash_counts_float_cash_sales_returns_and_pay_in_out()
        {
            var bob = Add("Bob", StaffRole.Cashier, "2222");
            long t0 = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() - 3_600_000;

            Sale(t0 - 60_000, 999, 999, 0, PaymentType.CASH); // before the shift: not counted
            var shift = _store.OpenShift(bob, 100, at: t0);
            Sale(t0 + 1_000, 20, 20, 0, PaymentType.CASH);
            Sale(t0 + 2_000, 30, 0, 30, PaymentType.CARD);
            Sale(t0 + 3_000, 50, 10, 15, PaymentType.SPLIT);   // 10 cash + 15 card, rest is not counted as cash
            Sale(t0 + 4_000, 40, 5, 0, PaymentType.DEBT);      // 5 cash advance, 35 on credit
            CashReturn(t0 + 5_000, 8, 0);
            _store.AddMovement(shift.Guid, payIn: true, 25, "Change from bank", bob, at: t0 + 6_000);
            _store.AddMovement(shift.Guid, payIn: false, 12.5, "Cleaner", bob, at: t0 + 7_000);

            var s = _store.BuildSummary(shift.Guid, until: t0 + 10_000);
            Assert.Equal(4, s.SalesCount);
            Assert.Equal(140, s.GrossSales);
            Assert.Equal(35, s.CashSales);
            Assert.Equal(45, s.CardSales);
            Assert.Equal(60, s.CreditSales);
            Assert.Equal(8, s.CashRefunds);
            Assert.Equal(132, s.NetSales);
            // 100 + 35 − 8 + 25 − 12.5
            Assert.Equal(139.5, s.ExpectedCash);
        }

        [Fact]
        public void Closing_stores_expected_counted_and_difference()
        {
            var ann = Add("Ann", StaffRole.Owner, "1111");
            long t0 = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() - 3_600_000;
            var shift = _store.OpenShift(ann, 50, at: t0);
            Sale(t0 + 1_000, 20, 20, 0, PaymentType.CASH);

            var closed = _store.CloseShift(shift.Guid, 65, ann, "short by 5", at: t0 + 2_000);
            Assert.False(closed.Shift.IsOpen);
            Assert.Equal(70, closed.Shift.ExpectedCash);
            Assert.Equal(65, closed.Shift.CountedCash);
            Assert.Equal(-5, closed.Shift.Difference);
            Assert.Null(_store.GetOpenShift());

            // A sale after closing does not change the closed shift
            Sale(t0 + 3_000, 40, 40, 0, PaymentType.CASH);
            Assert.Equal(20, _store.BuildSummary(shift.Guid).GrossSales);

            var next = _store.OpenShift(ann, 65, at: t0 + 4_000);
            Assert.Equal(shift.Number + 1, next.Number);
        }

        [Fact]
        public void Only_one_shift_is_open_at_a_time()
        {
            var a = _store.OpenShift(null, 10);
            var b = _store.OpenShift(null, 99);
            Assert.Equal(a.Guid, b.Guid);
            Assert.Equal(10, b.OpeningCash);
        }

        [Fact]
        public void Expected_cash_formula_includes_credit_payments()
        {
            Assert.Equal(150, ShiftSummary.ExpectedCashOf(100, 40, 10, 30, 0, 10));
        }

        [Fact]
        public void Sale_is_stamped_with_cashier_and_shift()
        {
            var bob = Add("Bob", StaffRole.Cashier, "2222");
            var shift = _store.OpenShift(bob, 0);
            var sale = Sale(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(), 10, 10, 0, PaymentType.CASH);
            _store.TagSale(sale.Guid, bob, shift.Guid);

            using var c = new SqliteConnection("Data Source=" + _db.DatabaseFilePath);
            c.Open();
            using var cmd = c.CreateCommand();
            cmd.CommandText = "SELECT staff_name, shift_guid FROM sales WHERE guid=@g";
            cmd.Parameters.AddWithValue("@g", sale.Guid);
            using var r = cmd.ExecuteReader();
            Assert.True(r.Read());
            Assert.Equal("Bob", r.GetString(0));
            Assert.Equal(shift.Guid, r.GetString(1));
        }

        [Fact]
        public void Z_report_lines_fit_a_58mm_receipt()
        {
            var ann = Add("Ann Very-Long-Name Example", StaffRole.Owner, "1111");
            long t0 = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() - 3_600_000;
            var shift = _store.OpenShift(ann, 100, at: t0);
            Sale(t0 + 1_000, 1234.5, 1234.5, 0, PaymentType.CASH);
            _store.AddMovement(shift.Guid, false, 20, "Paid the supplier for an urgent delivery of cables", ann, at: t0 + 2_000);
            var s = _store.CloseShift(shift.Guid, 1300, ann, "Counted twice", at: t0 + 3_000);

            var lines = ZReport.BuildLines(s);
            Assert.Equal("Z-REPORT", lines[0]);
            Assert.All(lines.SelectMany(l => l.Split(Environment.NewLine)), l => Assert.True(l.Length <= ZReport.Width, $"Too long: '{l}'"));
            Assert.Contains(lines, l => l.StartsWith("Short"));
        }
    }
}
