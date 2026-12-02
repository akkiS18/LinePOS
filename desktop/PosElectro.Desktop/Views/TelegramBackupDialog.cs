using System;
using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using PosElectro.Desktop.Services;

namespace PosElectro.Desktop.Views;

/// <summary>⚙ → "Telegram zaxira": botga ulanish, kunlik vaqt va "Hozir yuborish" (telefondagi bo'limning kompyuter nusxasi).</summary>
public sealed class TelegramBackupDialog : Window
{
    private readonly TelegramBackupRunner _runner;

    public TelegramBackupDialog(TelegramBackupRunner runner)
    {
        _runner = runner;
        var card = ModalKit.Setup(this, "Telegram zaxira", 560);
        var outer = new StackPanel(); card.Child = outer;

        // Sarlavha
        var head = new Border { Padding = new Thickness(24, 20, 24, 14), BorderThickness = new Thickness(0, 0, 0, 1) };
        ModalKit.Res(head, Border.BorderBrushProperty, "LineSoft");
        var headPanel = new StackPanel();
        headPanel.Children.Add(ModalKit.Text("Telegram zaxira", 18, "Ink", FontWeights.Bold));
        var headSub = ModalKit.Text("Baza va tovar rasmlari har kuni Telegramingizga yuboriladi. Kompyuter buzilsa ham hammasini qaytarib olasiz.", 13, "Ink3");
        headSub.Margin = new Thickness(0, 3, 0, 0); headPanel.Children.Add(headSub);
        head.Child = headPanel; outer.Children.Add(head);

        var panel = new StackPanel { Margin = new Thickness(24, 16, 24, 8) };
        outer.Children.Add(panel);

        // ---- 1. Ulanish ----
        var connCard = new Border { BorderThickness = new Thickness(1.5), CornerRadius = new CornerRadius(12), Padding = new Thickness(14) };
        var connPanel = new StackPanel(); connCard.Child = connPanel;
        var connTitle = ModalKit.Text("", 14, "Ink", FontWeights.Bold);
        var connSub = ModalKit.Text("", 13, "Ink2"); connSub.Margin = new Thickness(0, 2, 0, 0);
        connPanel.Children.Add(connTitle); connPanel.Children.Add(connSub);

        var connButtons = new WrapPanel { Margin = new Thickness(0, 12, 0, 0) };
        var openBot = ModalKit.Button(this, "1. Botni ochish (START)", "BtnSecondary");
        openBot.Margin = new Thickness(0, 0, 8, 0);
        var check = ModalKit.Button(this, "2. Ulanishni tekshirish", "BtnPrimary");
        check.Margin = new Thickness(0, 0, 8, 0);
        var disconnect = ModalKit.Button(this, "Uzish", "BtnDangerOutline");
        connButtons.Children.Add(openBot); connButtons.Children.Add(check); connButtons.Children.Add(disconnect);
        connPanel.Children.Add(connButtons);
        panel.Children.Add(connCard);

        // ---- 2. Avtomatik ----
        var autoRow = new DockPanel { Margin = new Thickness(0, 16, 0, 0) };
        var autoSwitch = new CheckBox { VerticalAlignment = VerticalAlignment.Center, Margin = new Thickness(14, 0, 0, 0), Style = (Style)FindResource("Switch"), ToolTip = "Har kuni avtomatik yuborish" };
        DockPanel.SetDock(autoSwitch, Dock.Right); autoRow.Children.Add(autoSwitch);
        var autoText = new StackPanel();
        autoText.Children.Add(ModalKit.Text("Har kuni avtomatik yuborish", 14, "Ink", FontWeights.Bold));
        var autoSub = ModalKit.Text("Kompyuter shu vaqtda o'chiq bo'lsa, keyingi yoqilganda yuboriladi", 13, "Ink3");
        autoSub.Margin = new Thickness(0, 2, 0, 0); autoText.Children.Add(autoSub);
        autoRow.Children.Add(autoText);
        panel.Children.Add(autoRow);

        var timeRow = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(0, 10, 0, 0) };
        var timeLabel = ModalKit.Label(this, "Yuborish vaqti"); timeLabel.VerticalAlignment = VerticalAlignment.Center; timeLabel.Margin = new Thickness(0, 0, 12, 0);
        var hourBox = new ComboBox { Width = 84, Style = (Style)FindResource("FieldCombo") };
        for (int h = 0; h < 24; h++) hourBox.Items.Add($"{h:00}");
        var colon = ModalKit.Text(":", 16, "Ink", FontWeights.Bold); colon.Margin = new Thickness(8, 0, 8, 0); colon.VerticalAlignment = VerticalAlignment.Center;
        var minuteBox = new ComboBox { Width = 84, Style = (Style)FindResource("FieldCombo") };
        for (int m = 0; m < 60; m += 5) minuteBox.Items.Add($"{m:00}");
        timeRow.Children.Add(timeLabel); timeRow.Children.Add(hourBox); timeRow.Children.Add(colon); timeRow.Children.Add(minuteBox);
        panel.Children.Add(timeRow);

        // ---- Holat ----
        var statusBox = new Border { CornerRadius = new CornerRadius(10), Padding = new Thickness(12, 10, 12, 10), Margin = new Thickness(0, 16, 0, 0) };
        ModalKit.Res(statusBox, Border.BackgroundProperty, "Surface2");
        var statusText = ModalKit.Text("", 13, "Ink2");
        statusBox.Child = statusText;
        panel.Children.Add(statusBox);

        var message = ModalKit.Text("", 13, "Ink2", FontWeights.SemiBold);
        message.Margin = new Thickness(0, 8, 0, 0); message.Visibility = Visibility.Collapsed;
        panel.Children.Add(message);

        // ---- Tugmalar ----
        var buttons = new Grid { Margin = new Thickness(24, 8, 24, 20) };
        buttons.ColumnDefinitions.Add(new ColumnDefinition());
        buttons.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(10) });
        buttons.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(2, GridUnitType.Star) });
        var close = ModalKit.Button(this, "Yopish", "BtnSecondary");
        close.IsCancel = true;
        var sendNow = ModalKit.Button(this, "Hozir Telegramga yuborish", "BtnPrimary");
        Grid.SetColumn(sendNow, 2);
        buttons.Children.Add(close); buttons.Children.Add(sendNow);
        outer.Children.Add(buttons);

        void Say(string text, bool bad)
        {
            message.Text = text;
            ModalKit.Res(message, TextBlock.ForegroundProperty, bad ? "Bad" : "Ok");
            message.Visibility = string.IsNullOrEmpty(text) ? Visibility.Collapsed : Visibility.Visible;
        }

        bool loading = true;
        void Refresh()
        {
            bool connected = _runner.IsConnected, busy = _runner.IsBusy;
            connTitle.Text = connected ? "Ulangan ✅" : "Ulanmagan";
            connSub.Text = connected
                ? $"Zaxira shu chatga boradi: {_runner.ChatName}"
                : "1) Botni oching va Telegramda START bosing. 2) Shu yerga qaytib \"Ulanishni tekshirish\" ni bosing.";
            ModalKit.Res(connCard, Border.BorderBrushProperty, connected ? "Ok" : "Accent");
            ModalKit.Res(connCard, Border.BackgroundProperty, connected ? "OkSoft" : "AccentSoft");
            openBot.Visibility = check.Visibility = connected ? Visibility.Collapsed : Visibility.Visible;
            disconnect.Visibility = connected ? Visibility.Visible : Visibility.Collapsed;

            loading = true;
            autoSwitch.IsChecked = _runner.AutoEnabled;
            hourBox.SelectedItem = $"{_runner.Hour:00}";
            var minute = _runner.Minute / 5 * 5;
            minuteBox.SelectedItem = $"{minute:00}";
            loading = false;
            autoSwitch.IsEnabled = hourBox.IsEnabled = minuteBox.IsEnabled = connected;

            var last = _runner.LastSuccess;
            statusText.Text = (busy ? "⏳ Yuborilmoqda… (rasmlar ko'p bo'lsa bir necha daqiqa olishi mumkin)" : _runner.LastStatus) +
                              (last.HasValue && !busy ? $"\nOxirgi muvaffaqiyatli zaxira: {last:dd.MM.yyyy HH:mm}" : "");
            sendNow.IsEnabled = connected && !busy;
            sendNow.Content = busy ? "Yuborilmoqda…" : "Hozir Telegramga yuborish";
        }

        openBot.Click += (_, _) =>
        {
            try { Process.Start(new ProcessStartInfo { FileName = _runner.StartLink, UseShellExecute = true }); Say("Telegramda START bosing, so'ng \"Ulanishni tekshirish\" ni bosing.", false); }
            catch { Clipboard.SetText(_runner.StartLink); Say("Havola nusxalandi — brauzerga qo'yib oching.", false); }
        };
        check.Click += async (_, _) =>
        {
            check.IsEnabled = false; Say("Tekshirilmoqda…", false);
            try
            {
                var chat = await _runner.TryConnectAsync();
                if (chat == null) Say("Hali START bosilmagan. Avval \"Botni ochish\" ni bosing, Telegramda START ni bosing va qayta tekshiring.", true);
                else Say($"Ulandi: {chat.Name}. Telegramga tasdiq xabari yuborildi.", false);
            }
            catch (Exception ex) { Say(ex.Message, true); }
            finally { check.IsEnabled = true; Refresh(); }
        };
        disconnect.Click += (_, _) =>
        {
            if (MessageBox.Show(this, "Telegram zaxira uziladi va boshqa yuborilmaydi. Davom etilsinmi?", "Uzish", MessageBoxButton.YesNo, MessageBoxImage.Question) != MessageBoxResult.Yes) return;
            _runner.Disconnect(); Say("", false); Refresh();
        };
        autoSwitch.Checked += (_, _) => { if (!loading) { _runner.AutoEnabled = true; Refresh(); } };
        autoSwitch.Unchecked += (_, _) => { if (!loading) { _runner.AutoEnabled = false; Refresh(); } };
        void SaveTime()
        {
            if (loading || hourBox.SelectedItem is not string h || minuteBox.SelectedItem is not string m) return;
            _runner.SetTime(int.Parse(h), int.Parse(m));
            Say($"Saqlandi: har kuni {h}:{m} da yuboriladi.", false);
        }
        hourBox.SelectionChanged += (_, _) => SaveTime();
        minuteBox.SelectionChanged += (_, _) => SaveTime();

        sendNow.Click += async (_, _) =>
        {
            Say("", false);
            var res = await _runner.SendNowAsync();
            Say(res.Ok ? res.Message : "Yuborilmadi: " + res.Message, !res.Ok);
            Refresh();
        };
        close.Click += (_, _) => Close();

        void OnStatus() => Dispatcher.BeginInvoke(new Action(Refresh));
        _runner.StatusChanged += OnStatus;
        Closed += (_, _) => _runner.StatusChanged -= OnStatus;
        PreviewKeyDown += (_, e) => { if (e.Key == Key.Escape) { Close(); e.Handled = true; } };
        Refresh();
    }
}
