using System;
using System.Globalization;
using System.Linq;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using PosElectro.Desktop.Services;
using PosElectro.Desktop.Staff;

namespace PosElectro.Desktop.Views;

/// <summary>Shared pieces for the staff and shift dialogs (built in code, same look as the other modals).</summary>
internal static class StaffUi
{
    public static StackPanel Header(Border card, string title, string subtitle, out StackPanel body)
    {
        var outer = new StackPanel(); card.Child = outer;
        var head = new Border { Padding = new Thickness(24, 20, 24, 14), BorderThickness = new Thickness(0, 0, 0, 1) };
        ModalKit.Res(head, Border.BorderBrushProperty, "LineSoft");
        var hp = new StackPanel();
        hp.Children.Add(ModalKit.Text(title, 18, "Ink", FontWeights.Bold));
        if (!string.IsNullOrEmpty(subtitle))
        {
            var sub = ModalKit.Text(subtitle, 13, "Ink3"); sub.Margin = new Thickness(0, 3, 0, 0); hp.Children.Add(sub);
        }
        head.Child = hp; outer.Children.Add(head);
        body = new StackPanel { Margin = new Thickness(24, 16, 24, 16) };
        outer.Children.Add(body);
        return outer;
    }

    public static TextBox MoneyBox(Window w, double? value = null)
    {
        var tb = new TextBox { Style = (Style)w.FindResource("FieldBoxBig"), Text = value.HasValue ? Cur.In(value.Value) : string.Empty, HorizontalContentAlignment = HorizontalAlignment.Right };
        tb.PreviewTextInput += (_, e) => { if (!e.Text.All(c => char.IsDigit(c) || c is '.' or ',' or ' ')) e.Handled = true; };
        tb.GotKeyboardFocus += (_, _) => tb.SelectAll();
        return tb;
    }

    public static bool TryMoney(TextBox tb, out double value)
    {
        var clean = Cur.Clean(tb.Text);
        if (clean.Length == 0) { value = 0; return true; }
        return double.TryParse(clean, NumberStyles.Any, CultureInfo.InvariantCulture, out value) && double.IsFinite(value) && value >= 0 && value < 1e12;
    }

    public static TextBlock Error(StackPanel body)
    {
        var e = ModalKit.Text("", 13, "Bad", FontWeights.SemiBold);
        e.Margin = new Thickness(0, 8, 0, 0); e.Visibility = Visibility.Collapsed;
        body.Children.Add(e);
        return e;
    }

    public static (Button Left, Button Right) Buttons(Window w, StackPanel outer, string left, string right, string rightStyle = "BtnPrimary")
    {
        var g = new Grid { Margin = new Thickness(24, 0, 24, 20) };
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(10) });
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(2, GridUnitType.Star) });
        var l = ModalKit.Button(w, left, "BtnSecondary");
        var r = ModalKit.Button(w, right, rightStyle);
        Grid.SetColumn(r, 2);
        g.Children.Add(l); g.Children.Add(r);
        outer.Children.Add(g);
        return (l, r);
    }

    public static FrameworkElement Field(Window w, string label, FrameworkElement input, double top = 12)
    {
        var p = new StackPanel { Margin = new Thickness(0, top, 0, 0) };
        p.Children.Add(ModalKit.Label(w, label));
        p.Children.Add(input);
        return p;
    }

    public static Border Chip(string text, string bg, string fg)
    {
        var b = new Border { CornerRadius = new CornerRadius(8), Padding = new Thickness(8, 3, 8, 3), VerticalAlignment = VerticalAlignment.Center,
                             Child = ModalKit.Text(text, 12, fg, FontWeights.SemiBold, wrap: false) };
        ModalKit.Res(b, Border.BackgroundProperty, bg);
        return b;
    }

    public static Window Owner() => Application.Current?.Windows.OfType<Window>().FirstOrDefault(x => x.IsActive) ?? Application.Current!.MainWindow;
}

/// <summary>Open shift, pay in / pay out, close shift and the Z-report.</summary>
public static class ShiftDialogs
{
    /// <summary>Asks for the opening cash and opens a shift. Returns true when a shift is open afterwards.</summary>
    public static bool OpenShift(Window? owner)
    {
        var w = new Window { Owner = owner ?? StaffUi.Owner() };
        var card = ModalKit.Setup(w, "Open shift", 440);
        var who = StaffSession.Current.CurrentStaff?.Name;
        var outer = StaffUi.Header(card, "Open a shift", who == null ? "Count the cash in the drawer before the first sale" : $"{who} · count the cash in the drawer before the first sale", out var body);
        var last = StaffSession.Current.Store.GetRecentShifts(1).FirstOrDefault();
        var amount = StaffUi.MoneyBox(w, last?.CountedCash);
        body.Children.Add(StaffUi.Field(w, $"Cash in the drawer now ({Cur.Code})", amount, 0));
        if (last?.CountedCash != null)
        {
            var hint = ModalKit.Text($"The last shift closed with {Cur.F(last.CountedCash.Value)} counted.", 12, "Ink3");
            hint.Margin = new Thickness(0, 8, 0, 0); body.Children.Add(hint);
        }
        var err = StaffUi.Error(body);
        var (cancel, ok) = StaffUi.Buttons(w, outer, "Not now", "Open shift");
        cancel.IsCancel = true;
        cancel.Click += (_, _) => w.DialogResult = false;
        ok.IsDefault = true;
        ok.Click += (_, _) =>
        {
            if (!StaffUi.TryMoney(amount, out var cash)) { err.Text = "Enter the amount as a number, for example 150.00"; err.Visibility = Visibility.Visible; return; }
            StaffSession.Current.StartShift(cash);
            w.DialogResult = true;
        };
        w.Loaded += (_, _) => amount.Focus();
        return w.ShowDialog() == true && StaffSession.Current.HasOpenShift;
    }

    /// <summary>Records cash put into (pay in) or taken out of (pay out) the drawer.</summary>
    public static void CashMovement(Window? owner)
    {
        if (!StaffSession.Current.HasOpenShift) { OpenShift(owner); return; }
        var w = new Window { Owner = owner ?? StaffUi.Owner() };
        var card = ModalKit.Setup(w, "Pay in / out", 460);
        var outer = StaffUi.Header(card, "Cash in or out", "For cash that is not a sale: change brought in, a supplier paid from the drawer, a bank deposit", out var body);

        var seg = new Border { Padding = new Thickness(3), CornerRadius = new CornerRadius(10) };
        ModalKit.Res(seg, Border.BackgroundProperty, "Surface2");
        var segGrid = new System.Windows.Controls.Primitives.UniformGrid { Rows = 1 };
        var outBtn = new Button { Content = "Pay out", Height = 36, Style = (Style)w.FindResource("SegTab") };
        var inBtn = new Button { Content = "Pay in", Height = 36, Style = (Style)w.FindResource("SegTab") };
        segGrid.Children.Add(outBtn); segGrid.Children.Add(inBtn);
        seg.Child = segGrid;
        body.Children.Add(seg);
        bool payIn = false;
        void Mode(bool isIn) { payIn = isIn; outBtn.Tag = !isIn; inBtn.Tag = isIn; }
        outBtn.Click += (_, _) => Mode(false);
        inBtn.Click += (_, _) => Mode(true);
        Mode(false);

        var amount = StaffUi.MoneyBox(w);
        body.Children.Add(StaffUi.Field(w, $"Amount ({Cur.Code})", amount));
        var reason = new TextBox { Style = (Style)w.FindResource("FieldBox"), MaxLength = 120 };
        body.Children.Add(StaffUi.Field(w, "Reason", reason));
        var err = StaffUi.Error(body);
        var (cancel, ok) = StaffUi.Buttons(w, outer, "Cancel", "Save");
        cancel.IsCancel = true;
        cancel.Click += (_, _) => w.DialogResult = false;
        ok.IsDefault = true;
        ok.Click += (_, _) =>
        {
            void Fail(string m) { err.Text = m; err.Visibility = Visibility.Visible; }
            if (!StaffUi.TryMoney(amount, out var v) || v <= 0) { Fail("Enter an amount greater than zero."); amount.Focus(); return; }
            if (string.IsNullOrWhiteSpace(reason.Text)) { Fail("Write a short reason, for example \"Paid the cleaner\"."); reason.Focus(); return; }
            StaffSession.Current.RecordMovement(payIn, v, reason.Text);
            w.DialogResult = true;
        };
        w.Loaded += (_, _) => amount.Focus();
        w.ShowDialog();
    }

    /// <summary>Blind cash count, then closes the shift and shows the Z-report.</summary>
    public static void CloseShift(Window? owner)
    {
        var shift = StaffSession.Current.OpenShift;
        if (shift == null) return;
        var w = new Window { Owner = owner ?? StaffUi.Owner() };
        var card = ModalKit.Setup(w, "Close shift", 460);
        var outer = StaffUi.Header(card, $"Close shift #{shift.Number}",
            "Count all the cash in the drawer and enter the total. The expected amount is shown after you close.", out var body);
        var amount = StaffUi.MoneyBox(w);
        body.Children.Add(StaffUi.Field(w, $"Counted cash ({Cur.Code})", amount, 0));
        var note = new TextBox { Style = (Style)w.FindResource("FieldBox"), MaxLength = 200 };
        body.Children.Add(StaffUi.Field(w, "Note (optional)", note));
        var err = StaffUi.Error(body);
        var (cancel, ok) = StaffUi.Buttons(w, outer, "Cancel", "Close shift");
        cancel.IsCancel = true;
        cancel.Click += (_, _) => w.DialogResult = false;
        ok.Click += (_, _) =>
        {
            if (amount.Text.Trim().Length == 0 || !StaffUi.TryMoney(amount, out var counted))
            { err.Text = "Enter the counted cash. Enter 0 if the drawer is empty."; err.Visibility = Visibility.Visible; amount.Focus(); return; }
            w.Tag = StaffSession.Current.EndShift(counted, note.Text);
            w.DialogResult = true;
        };
        w.Loaded += (_, _) => amount.Focus();
        if (w.ShowDialog() == true && w.Tag is ShiftSummary summary) ShowReport(owner, summary, justClosed: true);
    }

    /// <summary>Z-report preview with Print. For an open shift this is an X-report (totals so far).</summary>
    public static void ShowReport(Window? owner, ShiftSummary s, bool justClosed = false)
    {
        var w = new Window { Owner = owner ?? StaffUi.Owner() };
        var card = ModalKit.Setup(w, "Shift report", 560);
        var sh = s.Shift;
        var outer = StaffUi.Header(card, sh.IsOpen ? $"Shift #{sh.Number} so far" : $"Shift #{sh.Number} closed",
            sh.IsOpen ? "X-report: totals up to now. The shift stays open." : "Z-report", out var body);

        if (!sh.IsOpen && sh.Difference.HasValue)
        {
            var d = sh.Difference.Value;
            bool even = Math.Abs(d) < Cur.Eps;
            var banner = new Border { CornerRadius = new CornerRadius(12), Padding = new Thickness(14, 12, 14, 12), Margin = new Thickness(0, 0, 0, 12) };
            ModalKit.Res(banner, Border.BackgroundProperty, even ? "OkSoft" : d < 0 ? "BadSoft" : "WarnSoft");
            var bp = new DockPanel();
            var amountText = ModalKit.Text(even ? Cur.F(0) : (d > 0 ? "+" : "−") + Cur.F(Math.Abs(d)), 20, even ? "Ok" : d < 0 ? "Bad" : "Warn", FontWeights.Bold, wrap: false);
            DockPanel.SetDock(amountText, Dock.Right); bp.Children.Add(amountText);
            var left = new StackPanel();
            left.Children.Add(ModalKit.Text(even ? "Cash matches" : d < 0 ? "Cash is short" : "Cash is over", 15, "Ink", FontWeights.Bold));
            left.Children.Add(ModalKit.Text($"Expected {Cur.F(sh.ExpectedCash ?? 0)} · counted {Cur.F(sh.CountedCash ?? 0)}", 13, "Ink2"));
            bp.Children.Add(left);
            banner.Child = bp;
            body.Children.Add(banner);
        }

        var paper = new Border { CornerRadius = new CornerRadius(10), Padding = new Thickness(16), BorderThickness = new Thickness(1), MaxHeight = 420 };
        ModalKit.Res(paper, Border.BackgroundProperty, "Surface2");
        ModalKit.Res(paper, Border.BorderBrushProperty, "LineSoft");
        var text = new TextBlock { Text = ZReport.BuildText(s), FontFamily = new FontFamily("Consolas"), FontSize = 13, HorizontalAlignment = HorizontalAlignment.Center };
        ModalKit.Res(text, TextBlock.ForegroundProperty, "Ink");
        paper.Child = new ScrollViewer { Content = text, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        body.Children.Add(paper);
        var status = ModalKit.Text("", 13, "Ink2"); status.Margin = new Thickness(0, 8, 0, 0); status.Visibility = Visibility.Collapsed;
        body.Children.Add(status);

        var (close, print) = StaffUi.Buttons(w, outer, justClosed ? "Done" : "Close", "Print");
        close.IsCancel = true;
        close.Click += (_, _) => w.DialogResult = true;
        print.Click += (_, _) =>
        {
            var ok = new PrinterService(MainViewModelDb()).PrintTextLines(ZReport.BuildLines(s), $"Shift {sh.Number} report");
            status.Text = ok ? "Sent to the receipt printer." : "No receipt printer found. Choose one in the payment window first.";
            ModalKit.Res(status, TextBlock.ForegroundProperty, ok ? "Ok" : "Bad");
            status.Visibility = Visibility.Visible;
        };
        w.ShowDialog();
    }

    private static Data.DatabaseContext? MainViewModelDb() => ViewModels.MainViewModel.Instance?.Database;
}

/// <summary>⚙ → Staff and shifts: turn staff sign-in and shifts on/off, manage people, see past shifts.</summary>
public sealed class StaffSettingsDialog : Window
{
    private readonly StackPanel _list = new();
    private readonly StackPanel _shifts = new();

    public StaffSettingsDialog()
    {
        var card = ModalKit.Setup(this, "Staff and shifts", 600);
        var outer = StaffUi.Header(card, "Staff and shifts", "Who works at the register, and counting the cash drawer per shift", out var body);
        var session = StaffSession.Current;

        // Staff sign-in switch
        var staffSwitch = SwitchRow(body, "Staff sign-in with PIN",
            "Each person signs in with their own 4-digit PIN. Cashiers can't see profit or cost, and returns, price changes and product edits need a manager's PIN.",
            session.IsStaffMode, out var staffState);
        var err = ModalKit.Text("", 13, "Bad", FontWeights.SemiBold); err.Visibility = Visibility.Collapsed; err.Margin = new Thickness(0, 6, 0, 0);
        body.Children.Add(err);

        // People
        var peopleHead = new DockPanel { Margin = new Thickness(0, 16, 0, 6) };
        var add = ModalKit.Button(this, "+ Add person", "BtnSecondary"); add.Height = 34; add.Padding = new Thickness(12, 0, 12, 0);
        DockPanel.SetDock(add, Dock.Right); peopleHead.Children.Add(add);
        peopleHead.Children.Add(ModalKit.Label(this, "People"));
        body.Children.Add(peopleHead);
        body.Children.Add(new ScrollViewer { Content = _list, MaxHeight = 210, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });

        // Shifts switch
        var shiftSwitch = SwitchRow(body, "Shifts and cash count",
            "Open a shift with the starting cash before selling. At closing, count the drawer and print the Z-report.",
            session.ShiftsEnabled, out var shiftState, top: 18);

        var histHead = ModalKit.Label(this, "Recent shifts"); histHead.Margin = new Thickness(0, 16, 0, 6);
        body.Children.Add(histHead);
        body.Children.Add(new ScrollViewer { Content = _shifts, MaxHeight = 170, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });

        var closeRow = new Grid { Margin = new Thickness(24, 0, 24, 20) };
        var close = ModalKit.Button(this, "Done", "BtnPrimary"); close.IsCancel = true;
        close.Click += (_, _) => DialogResult = true;
        closeRow.Children.Add(close);
        outer.Children.Add(closeRow);

        void RefreshState()
        {
            staffState.Text = session.IsStaffMode ? "On" : "Off — anyone at this PC can do everything";
            shiftState.Text = session.ShiftsEnabled ? (session.HasOpenShift ? $"On · shift #{session.OpenShift!.Number} is open" : "On · no shift open") : "Off";
        }

        staffSwitch.Click += (_, _) =>
        {
            err.Visibility = Visibility.Collapsed;
            if (staffSwitch.IsChecked == true)
            {
                if (session.Store.ActiveOwnerCount() == 0)
                {
                    // First owner = the person turning it on
                    var created = StaffEditDialog.Show(this, null, firstOwner: true);
                    if (!created) { staffSwitch.IsChecked = false; return; }
                }
                var e = session.SetStaffMode(true);
                if (e != null) { staffSwitch.IsChecked = false; err.Text = e; err.Visibility = Visibility.Visible; return; }
                // The owner who just turned it on stays signed in
                if (!session.IsSignedIn)
                {
                    var owner = session.Store.GetStaff(false).FirstOrDefault(s => s.Role == StaffRole.Owner);
                    if (owner != null) session.SignInAs(owner);
                }
            }
            else session.SetStaffMode(false);
            Reload(); RefreshState();
        };
        shiftSwitch.Click += (_, _) => { session.SetShiftsEnabled(shiftSwitch.IsChecked == true); Reload(); RefreshState(); };
        add.Click += (_, _) => { if (StaffEditDialog.Show(this, null)) { session.RefreshCurrent(); Reload(); RefreshState(); } };

        Reload();
        RefreshState();
    }

    private CheckBox SwitchRow(StackPanel body, string title, string text, bool on, out TextBlock state, double top = 0)
    {
        var box = new Border { BorderThickness = new Thickness(1), CornerRadius = new CornerRadius(12), Padding = new Thickness(14), Margin = new Thickness(0, top, 0, 0) };
        ModalKit.Res(box, Border.BorderBrushProperty, "Line");
        var dp = new DockPanel();
        var sw = new CheckBox { IsChecked = on, VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(14, 0, 0, 0), Style = (Style)FindResource("Switch") };
        DockPanel.SetDock(sw, Dock.Right); dp.Children.Add(sw);
        var p = new StackPanel();
        var head = new StackPanel { Orientation = Orientation.Horizontal };
        head.Children.Add(ModalKit.Text(title, 14, "Ink", FontWeights.Bold, wrap: false));
        state = ModalKit.Text("", 13, "Accent", FontWeights.SemiBold, wrap: false); state.Margin = new Thickness(10, 0, 0, 0);
        head.Children.Add(state);
        p.Children.Add(head);
        var t = ModalKit.Text(text, 13, "Ink2"); t.Margin = new Thickness(0, 4, 0, 0); p.Children.Add(t);
        dp.Children.Add(p);
        box.Child = dp;
        body.Children.Add(box);
        return sw;
    }

    private void Reload()
    {
        var session = StaffSession.Current;
        _list.Children.Clear();
        var people = session.Store.GetStaff();
        if (people.Count == 0)
            _list.Children.Add(ModalKit.Text("No one yet. Turning on staff sign-in asks for the owner first.", 13, "Ink3"));
        foreach (var s in people)
        {
            var row = new Border { BorderThickness = new Thickness(0, 0, 0, 1), Padding = new Thickness(4, 8, 4, 8) };
            ModalKit.Res(row, Border.BorderBrushProperty, "LineSoft");
            var dp = new DockPanel();
            var edit = ModalKit.Button(this, "Edit", "BtnSecondary"); edit.Height = 32; edit.Padding = new Thickness(12, 0, 12, 0);
            DockPanel.SetDock(edit, Dock.Right); dp.Children.Add(edit);
            var roleChip = StaffUi.Chip(s.RoleDisplay, s.Role == StaffRole.Cashier ? "Surface2" : "AccentSoft", s.Role == StaffRole.Cashier ? "Ink2" : "AccentInk");
            roleChip.Margin = new Thickness(0, 0, 10, 0);
            DockPanel.SetDock(roleChip, Dock.Right); dp.Children.Add(roleChip);
            var name = ModalKit.Text(s.Name + (s.IsActive ? "" : "  (inactive)"), 14, s.IsActive ? "Ink" : "Ink3", FontWeights.SemiBold, wrap: false);
            name.VerticalAlignment = VerticalAlignment.Center;
            dp.Children.Add(name);
            row.Child = dp;
            var member = s;
            edit.Click += (_, _) => { if (StaffEditDialog.Show(this, member)) { session.RefreshCurrent(); Reload(); } };
            _list.Children.Add(row);
        }

        _shifts.Children.Clear();
        var shifts = session.Store.GetRecentShifts(30);
        if (shifts.Count == 0) _shifts.Children.Add(ModalKit.Text("No shifts yet.", 13, "Ink3"));
        foreach (var sh in shifts)
        {
            var row = new Border { BorderThickness = new Thickness(0, 0, 0, 1), Padding = new Thickness(4, 6, 4, 6) };
            ModalKit.Res(row, Border.BorderBrushProperty, "LineSoft");
            var dp = new DockPanel();
            var view = ModalKit.Button(this, "Report", "BtnSecondary"); view.Height = 30; view.Padding = new Thickness(10, 0, 10, 0);
            DockPanel.SetDock(view, Dock.Right); dp.Children.Add(view);
            if (sh.Difference is double d && Math.Abs(d) >= Cur.Eps)
            {
                var c = StaffUi.Chip((d > 0 ? "+" : "−") + Cur.F(Math.Abs(d)), d < 0 ? "BadSoft" : "WarnSoft", d < 0 ? "Bad" : "Warn");
                c.Margin = new Thickness(0, 0, 10, 0); DockPanel.SetDock(c, Dock.Right); dp.Children.Add(c);
            }
            else if (sh.IsOpen)
            {
                var c = StaffUi.Chip("Open", "OkSoft", "Ok"); c.Margin = new Thickness(0, 0, 10, 0); DockPanel.SetDock(c, Dock.Right); dp.Children.Add(c);
            }
            var opened = DateTimeOffset.FromUnixTimeMilliseconds(sh.OpenedAt).LocalDateTime;
            var closed = sh.ClosedAt.HasValue ? DateTimeOffset.FromUnixTimeMilliseconds(sh.ClosedAt.Value).LocalDateTime.ToString("HH:mm") : "now";
            var who = string.IsNullOrWhiteSpace(sh.OpenedByName) ? "" : " · " + sh.OpenedByName;
            var t = ModalKit.Text($"#{sh.Number} · {opened:d MMM, HH:mm}–{closed}{who}", 13, "Ink", wrap: false);
            t.VerticalAlignment = VerticalAlignment.Center;
            dp.Children.Add(t);
            row.Child = dp;
            var guid = sh.Guid;
            view.Click += (_, _) => ShiftDialogs.ShowReport(this, session.Store.BuildSummary(guid));
            _shifts.Children.Add(row);
        }
    }
}

/// <summary>Add or edit one person: name, role, PIN, active.</summary>
public static class StaffEditDialog
{
    public static bool Show(Window owner, StaffMember? member, bool firstOwner = false)
    {
        var w = new Window { Owner = owner };
        var card = ModalKit.Setup(w, member == null ? "Add person" : "Edit person", 460);
        var outer = StaffUi.Header(card,
            firstOwner ? "Set up the owner" : member == null ? "Add a person" : $"Edit {member.Name}",
            firstOwner ? "You are the owner. Your PIN opens everything, including these settings." : "PINs must be different for each person", out var body);

        var name = new TextBox { Style = (Style)w.FindResource("FieldBox"), MaxLength = 40, Text = member?.Name ?? string.Empty };
        body.Children.Add(StaffUi.Field(w, "Name", name, 0));

        var role = new ComboBox { Style = (Style)w.FindResource("FieldCombo"), ItemsSource = new[] { "Owner", "Manager", "Cashier" },
                                  SelectedIndex = firstOwner ? 0 : (int)(member?.Role ?? StaffRole.Cashier), IsEnabled = !firstOwner };
        body.Children.Add(StaffUi.Field(w, "Role", role));
        var roleHint = ModalKit.Text("", 12, "Ink3"); roleHint.Margin = new Thickness(0, 6, 0, 0);
        body.Children.Add(roleHint);
        void Hint() => roleHint.Text = role.SelectedIndex switch
        {
            0 => "Everything, including staff, store setup and restoring backups.",
            1 => "Sells, does returns, changes prices, sees profit and cost, closes shifts. No staff or store settings.",
            _ => "Sells, takes credit payments, opens and closes shifts. Asks a manager for returns, price changes and product edits."
        };
        role.SelectionChanged += (_, _) => Hint();
        Hint();

        var pins = new Grid { Margin = new Thickness(0, 12, 0, 0) };
        pins.ColumnDefinitions.Add(new ColumnDefinition());
        pins.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(14) });
        pins.ColumnDefinitions.Add(new ColumnDefinition());
        PasswordBox Pin()
        {
            var pb = new PasswordBox { MaxLength = 4, HorizontalContentAlignment = HorizontalAlignment.Center, PasswordChar = '●', Style = (Style)w.FindResource("FieldPassword") };
            pb.PreviewTextInput += (_, e) => { if (!e.Text.All(char.IsDigit)) e.Handled = true; };
            DataObject.AddPastingHandler(pb, (_, e) => e.CancelCommand());
            return pb;
        }
        var p1 = Pin(); var p2 = Pin();
        var c1 = StaffUi.Field(w, member == null ? "PIN (4 digits)" : "New PIN (leave empty to keep)", p1, 0);
        var c2 = StaffUi.Field(w, "Repeat PIN", p2, 0); Grid.SetColumn(c2, 2);
        pins.Children.Add(c1); pins.Children.Add(c2);
        body.Children.Add(pins);

        CheckBox? active = null;
        if (member != null)
        {
            active = new CheckBox { Content = "Active (can sign in)", IsChecked = member.IsActive, Margin = new Thickness(0, 14, 0, 0) };
            body.Children.Add(active);
        }
        var err = StaffUi.Error(body);
        var (cancel, save) = StaffUi.Buttons(w, outer, "Cancel", "Save");
        cancel.IsCancel = true;
        cancel.Click += (_, _) => w.DialogResult = false;
        save.Click += (_, _) =>
        {
            void Fail(string m) { err.Text = m; err.Visibility = Visibility.Visible; }
            string? pin = null;
            if (p1.Password.Length > 0 || p2.Password.Length > 0 || member == null)
            {
                if (!StaffStore.IsValidPin(p1.Password)) { Fail("The PIN must be exactly 4 digits."); p1.Focus(); return; }
                if (p1.Password != p2.Password) { Fail("The two PINs don't match."); p2.Clear(); p2.Focus(); return; }
                pin = p1.Password;
            }
            var e = StaffSession.Current.Store.Save(member?.Guid, name.Text, (StaffRole)Math.Max(0, role.SelectedIndex), pin, active?.IsChecked ?? true);
            if (e != null) { Fail(e); return; }
            w.DialogResult = true;
        };
        w.Loaded += (_, _) => name.Focus();
        return w.ShowDialog() == true;
    }
}
