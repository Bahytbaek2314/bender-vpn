using System.Drawing.Drawing2D;

namespace Magga;

static class Program
{
    [STAThread]
    static void Main()
    {
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);
        Application.SetHighDpiMode(HighDpiMode.SystemAware);
        Application.Run(new Desk());
    }
}

sealed class Place
{
    public required string Key { get; init; }
    public required string Country { get; init; }
    public required string City { get; init; }
    public required int Ping { get; init; }
    public required string Flag { get; init; }
}

sealed class Desk : Form
{
    static readonly Color Ink = Color.FromArgb(5, 5, 5);
    static readonly Color PanelBg = Color.FromArgb(18, 18, 22);
    static readonly Color Card = Color.FromArgb(26, 26, 32);
    static readonly Color Accent = Color.FromArgb(179, 136, 255);
    static readonly Color AccentDim = Color.FromArgb(42, 32, 64);
    static readonly Color Ok = Color.FromArgb(61, 220, 132);
    static readonly Color Warn = Color.FromArgb(255, 154, 60);
    static readonly Color Muted = Color.FromArgb(141, 141, 152);
    static readonly Color Fg = Color.FromArgb(245, 245, 246);

    static readonly Place[] Places =
    {
        new() { Key = "ALMATY", Country = "Казахстан", City = "Алматы", Ping = 12, Flag = "kz" },
        new() { Key = "GERMANY", Country = "Германия", City = "Франкфурт", Ping = 23, Flag = "de" },
        new() { Key = "FRANCE", Country = "Франция", City = "Париж", Ping = 31, Flag = "fr" },
        new() { Key = "RUSSIA", Country = "Россия", City = "Москва", Ping = 18, Flag = "ru" },
        new() { Key = "ENGLAND", Country = "Англия", City = "Лондон", Ping = 41, Flag = "gb" },
        new() { Key = "NETHERLANDS", Country = "Нидерланды", City = "Амстердам", Ping = 28, Flag = "nl" },
    };

    readonly Panel stage = new() { Dock = DockStyle.Fill, BackColor = Ink };
    readonly Label note = new() { Dock = DockStyle.Bottom, Height = 0, ForeColor = Accent, TextAlign = ContentAlignment.MiddleLeft, Padding = new Padding(16, 0, 0, 0) };
    readonly Panel nav = new() { Dock = DockStyle.Bottom, Height = 64, BackColor = PanelBg };
    readonly System.Windows.Forms.Timer clock = new() { Interval = 1000 };

    string page = "home";
    string server = "ALMATY";
    string link = "off";
    string proKey = "";
    string draft = "";
    int tick;
    int job;
    DateTime since;

    public Desk()
    {
        Text = "MAGGA VPN";
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(420, 760);
        BackColor = Ink;
        ForeColor = Fg;
        Font = new Font("Segoe UI", 11);

        var names = new[] { "Главная", "Premium", "Локации", "Настройки" };
        var keys = new[] { "home", "premium", "locations", "settings" };
        for (var i = 0; i < 4; i++)
        {
            var key = keys[i];
            var tab = new Button
            {
                Text = names[i],
                Bounds = new Rectangle(i * 105, 8, 105, 48),
                FlatStyle = FlatStyle.Flat,
                ForeColor = Muted,
                BackColor = PanelBg,
                Font = new Font("Segoe UI", 9)
            };
            tab.FlatAppearance.BorderSize = 0;
            tab.Click += (_, _) => ShowPage(key);
            nav.Controls.Add(tab);
        }

        Controls.Add(stage);
        Controls.Add(note);
        Controls.Add(nav);
        clock.Tick += (_, _) =>
        {
            tick++;
            RefreshPings();
        };
        clock.Start();
        ShowPage("home");
    }

    Place Current => Places.First(p => p.Key == server);

    int Live(int basePing, int salt) => Math.Max(8, basePing + ((tick + salt) * 3) % 7 - 3);

    void ShowPage(string next)
    {
        page = next;
        stage.Controls.Clear();
        PaintNav();
        if (page == "home") BuildHome();
        else if (page == "locations") BuildLocations();
        else if (page == "premium") BuildPremium();
        else BuildSettings();
    }

    void PaintNav()
    {
        var keys = new[] { "home", "premium", "locations", "settings" };
        for (var i = 0; i < nav.Controls.Count; i++)
        {
            var tab = (Button)nav.Controls[i];
            var on = keys[i] == page;
            tab.ForeColor = on ? Accent : Muted;
            tab.BackColor = on ? AccentDim : PanelBg;
        }
    }

    void SetNote(string text)
    {
        note.Text = text;
        note.Height = text.Length == 0 ? 0 : 32;
    }

    void RefreshPings()
    {
        Walk(stage);
    }

    void Walk(Control parent)
    {
        foreach (Control control in parent.Controls)
        {
            if (control.Tag is int[] pair && control is Label ping)
                ping.Text = Live(pair[0], pair[1]) + " ms";
            if (control.Tag as string == "status" && link == "on")
                control.Text = "Подключено · " + (DateTime.Now - since).ToString(@"mm\:ss");
            if (control.HasChildren) Walk(control);
        }
    }

    void BuildHome()
    {
        var ping = Live(Current.Ping, Current.Ping);
        stage.Controls.Add(LabelAt("MAGGA", 0, 28, 420, 36, 18, FontStyle.Bold, Fg, ContentAlignment.MiddleCenter));
        var power = new Button
        {
            Bounds = new Rectangle(130, 110, 160, 160),
            FlatStyle = FlatStyle.Flat,
            Font = new Font("Segoe UI", 32, FontStyle.Bold),
            Text = link == "on" ? "✓" : "⏻",
            BackColor = Card,
            ForeColor = link == "on" ? Ok : link == "connecting" ? Warn : Accent
        };
        power.FlatAppearance.BorderSize = 0;
        power.Click += (_, _) => Toggle();
        power.HandleCreated += (_, _) =>
        {
            using var path = new GraphicsPath();
            path.AddEllipse(0, 0, power.Width - 1, power.Height - 1);
            power.Region = new Region(path);
        };
        stage.Controls.Add(power);
        var status = link == "on"
            ? "Подключено · " + (DateTime.Now - since).ToString(@"mm\:ss")
            : link == "connecting" ? "Подключение..." : "Отключено";
        var tone = link == "on" ? Ok : link == "connecting" ? Warn : Muted;
        var statusLabel = LabelAt(status, 16, 290, 388, 32, 12, FontStyle.Regular, tone, ContentAlignment.MiddleCenter);
        statusLabel.Tag = "status";
        stage.Controls.Add(statusLabel);

        var card = new Panel { Bounds = new Rectangle(20, 350, 380, 72), BackColor = Card, Cursor = Cursors.Hand };
        card.Controls.Add(Flag(Current.Flag, 14, 18));
        card.Controls.Add(LabelAt(Current.Country, 64, 12, 160, 26, 12, FontStyle.Regular, Fg, ContentAlignment.MiddleLeft));
        card.Controls.Add(LabelAt(Current.City, 64, 36, 160, 22, 10, FontStyle.Regular, Muted, ContentAlignment.MiddleLeft));
        var pingLabel = LabelAt(ping + " ms", 220, 20, 72, 28, 11, FontStyle.Regular, ping <= 80 ? Ok : Warn, ContentAlignment.MiddleRight);
        pingLabel.Tag = new[] { Current.Ping, Current.Ping };
        card.Controls.Add(pingLabel);
        card.Controls.Add(Bars(ping, 300, 26));
        card.Controls.Add(LabelAt("›", 336, 16, 28, 36, 16, FontStyle.Regular, Muted, ContentAlignment.MiddleCenter));
        card.Click += (_, _) => ShowPage("locations");
        foreach (Control child in card.Controls) child.Click += (_, _) => ShowPage("locations");
        stage.Controls.Add(card);
    }

    void BuildLocations()
    {
        stage.Controls.Add(LabelAt("Локации", 20, 16, 380, 40, 22, FontStyle.Bold, Fg, ContentAlignment.MiddleLeft));
        var scroll = new Panel { Bounds = new Rectangle(0, 64, 420, 620), AutoScroll = true, BackColor = Ink };
        var y = 0;
        for (var i = 0; i < Places.Length; i++)
        {
            var place = Places[i];
            var chosen = place.Key == server;
            var row = new Panel { Bounds = new Rectangle(16, y, 372, 68), BackColor = chosen ? AccentDim : Card, Cursor = Cursors.Hand };
            var captured = place;
            void Pick(object? _, EventArgs __) => Choose(captured);
            row.Click += Pick;
            row.Controls.Add(Flag(place.Flag, 12, 16));
            row.Controls.Add(LabelAt(place.Country, 62, 8, 150, 28, 12, FontStyle.Regular, chosen ? Accent : Fg, ContentAlignment.MiddleLeft));
            row.Controls.Add(LabelAt(place.City, 62, 34, 150, 22, 10, FontStyle.Regular, Muted, ContentAlignment.MiddleLeft));
            row.Controls.Add(LabelAt("♛", 214, 18, 24, 28, 12, FontStyle.Regular, Accent, ContentAlignment.MiddleCenter));
            var ms = Live(place.Ping, place.Ping + i);
            var pingLabel = LabelAt(ms + " ms", 238, 18, 64, 28, 10, FontStyle.Regular, Ok, ContentAlignment.MiddleRight);
            pingLabel.Tag = new[] { place.Ping, place.Ping + i };
            row.Controls.Add(pingLabel);
            row.Controls.Add(Bars(ms, 308, 24));
            if (chosen) row.Controls.Add(LabelAt("✓", 338, 18, 24, 28, 12, FontStyle.Regular, Accent, ContentAlignment.MiddleCenter));
            foreach (Control child in row.Controls) child.Click += Pick;
            scroll.Controls.Add(row);
            y += 76;
        }
        stage.Controls.Add(scroll);
    }

    void BuildPremium()
    {
        var has = proKey.Length > 0;
        stage.Controls.Add(LabelAt("Premium", 20, 16, 380, 40, 22, FontStyle.Bold, Fg, ContentAlignment.MiddleLeft));
        stage.Controls.Add(LabelAt(has ? "Ключ активен" : "Ключа нет", 20, 58, 380, 28, 14, FontStyle.Regular, has ? Ok : Muted, ContentAlignment.MiddleLeft));
        if (has)
        {
            var card = new Panel { Bounds = new Rectangle(20, 104, 380, 140), BackColor = Card };
            card.Controls.Add(LabelAt("Ключ", 16, 12, 340, 22, 10, FontStyle.Regular, Muted, ContentAlignment.MiddleLeft));
            card.Controls.Add(LabelAt(proKey, 16, 36, 348, 40, 12, FontStyle.Regular, Fg, ContentAlignment.TopLeft));
            var drop = ButtonAt("Удалить ключ", 16, 88, 348, 40, Card, Muted);
            drop.Click += (_, _) =>
            {
                proKey = "";
                draft = "";
                link = "off";
                SetNote("Ключ удалён");
                ShowPage("premium");
            };
            card.Controls.Add(drop);
            stage.Controls.Add(card);
            return;
        }

        var steps = new Panel { Bounds = new Rectangle(20, 104, 380, 110), BackColor = Card };
        steps.Controls.Add(LabelAt("1. Оплати подписку в Telegram-боте", 16, 12, 348, 24, 11, FontStyle.Regular, Fg, ContentAlignment.MiddleLeft));
        steps.Controls.Add(LabelAt("2. Скопируй ключ из бота", 16, 40, 348, 24, 11, FontStyle.Regular, Fg, ContentAlignment.MiddleLeft));
        steps.Controls.Add(LabelAt("3. Вставь ключ ниже", 16, 68, 348, 24, 11, FontStyle.Regular, Fg, ContentAlignment.MiddleLeft));
        stage.Controls.Add(steps);
        var box = new TextBox
        {
            Bounds = new Rectangle(20, 230, 380, 36),
            BackColor = Card,
            ForeColor = Fg,
            BorderStyle = BorderStyle.FixedSingle,
            Text = draft
        };
        box.TextChanged += (_, _) => draft = box.Text;
        stage.Controls.Add(box);
        var save = ButtonAt("Активировать Premium", 20, 280, 380, 44, Accent, Ink);
        save.Click += (_, _) =>
        {
            if (draft.Trim().Length == 0)
            {
                SetNote("Вставь ключ");
                return;
            }
            proKey = draft.Trim();
            SetNote("Premium включён");
            ShowPage("premium");
        };
        stage.Controls.Add(save);
    }

    void BuildSettings()
    {
        stage.Controls.Add(LabelAt("Настройки", 20, 16, 380, 40, 22, FontStyle.Bold, Fg, ContentAlignment.MiddleLeft));
        AddSetting(72, "Поддержка", "Ключ Premium приходит из Telegram-бота. Если не пришёл, напиши туда же.");
        AddSetting(140, "Наш Telegram", "Бот присылает ключ Premium. Его нужно вставить во вкладке Premium.");
    }

    void AddSetting(int y, string title, string body)
    {
        var row = ButtonAt(title + "          ›", 20, y, 380, 56, Card, Fg);
        row.TextAlign = ContentAlignment.MiddleLeft;
        row.Padding = new Padding(16, 0, 0, 0);
        row.Click += (_, _) => MessageBox.Show(this, body, title);
        stage.Controls.Add(row);
    }

    void Choose(Place place)
    {
        if (proKey.Length == 0)
        {
            NeedKey();
            return;
        }
        link = "off";
        server = place.Key;
        SetNote("");
        ShowPage("home");
    }

    void Toggle()
    {
        if (link != "off")
        {
            job++;
            link = "off";
            ShowPage("home");
            return;
        }
        if (proKey.Length == 0)
        {
            NeedKey();
            return;
        }
        var mine = ++job;
        link = "connecting";
        SetNote("");
        ShowPage("home");
        var wait = new System.Windows.Forms.Timer { Interval = 1400 };
        wait.Tick += (_, _) =>
        {
            wait.Stop();
            wait.Dispose();
            if (job != mine) return;
            link = "on";
            since = DateTime.Now;
            ShowPage("home");
        };
        wait.Start();
    }

    void NeedKey()
    {
        using var box = new Form
        {
            Text = "Premium",
            FormBorderStyle = FormBorderStyle.FixedDialog,
            StartPosition = FormStartPosition.CenterParent,
            ClientSize = new Size(320, 150),
            BackColor = PanelBg,
            ForeColor = Fg,
            MaximizeBox = false,
            MinimizeBox = false
        };
        box.Controls.Add(LabelAt("Нужен ключ Premium", 16, 20, 288, 32, 12, FontStyle.Regular, Fg, ContentAlignment.MiddleLeft));
        var close = ButtonAt("Закрыть", 16, 80, 136, 40, Card, Fg);
        var go = ButtonAt("Подписка", 168, 80, 136, 40, Accent, Ink);
        close.Click += (_, _) => box.Close();
        go.Click += (_, _) =>
        {
            box.Close();
            ShowPage("premium");
        };
        box.Controls.Add(close);
        box.Controls.Add(go);
        box.ShowDialog(this);
    }

    Label LabelAt(string text, int x, int y, int w, int h, int size, FontStyle style, Color color, ContentAlignment align)
    {
        return new Label
        {
            Text = text,
            Bounds = new Rectangle(x, y, w, h),
            Font = new Font("Segoe UI", size, style),
            ForeColor = color,
            BackColor = Color.Transparent,
            TextAlign = align,
            AutoEllipsis = true
        };
    }

    Button ButtonAt(string text, int x, int y, int w, int h, Color back, Color fore)
    {
        var button = new Button
        {
            Text = text,
            Bounds = new Rectangle(x, y, w, h),
            FlatStyle = FlatStyle.Flat,
            BackColor = back,
            ForeColor = fore,
            Font = new Font("Segoe UI", 11)
        };
        button.FlatAppearance.BorderSize = 0;
        return button;
    }

    Panel Flag(string code, int x, int y)
    {
        Color[] bands = code switch
        {
            "de" => new[] { Color.Black, Color.FromArgb(220, 40, 40), Color.FromArgb(255, 204, 0) },
            "fr" => new[] { Color.FromArgb(0, 85, 164), Color.White, Color.FromArgb(239, 65, 53) },
            "ru" => new[] { Color.White, Color.FromArgb(0, 57, 166), Color.FromArgb(213, 43, 30) },
            "gb" => new[] { Color.FromArgb(1, 33, 105), Color.White, Color.FromArgb(200, 16, 46) },
            "nl" => new[] { Color.FromArgb(174, 28, 40), Color.White, Color.FromArgb(33, 70, 139) },
            _ => new[] { Color.FromArgb(0, 174, 239), Color.FromArgb(0, 174, 239), Color.FromArgb(255, 204, 0) }
        };
        var vertical = code is "fr" or "gb";
        var box = new Panel { Bounds = new Rectangle(x, y, 40, 28), BackColor = Card };
        box.Paint += (_, e) =>
        {
            var g = e.Graphics;
            if (vertical)
            {
                var w = box.Width / 3;
                for (var i = 0; i < 3; i++) g.FillRectangle(new SolidBrush(bands[i]), i * w, 0, w + 1, box.Height);
            }
            else
            {
                var h = box.Height / 3;
                for (var i = 0; i < 3; i++) g.FillRectangle(new SolidBrush(bands[i]), 0, i * h, box.Width, h + 1);
            }
        };
        return box;
    }

    Panel Bars(int ping, int x, int y)
    {
        var lit = ping <= 50 ? 4 : ping <= 80 ? 3 : ping <= 130 ? 2 : 1;
        var color = ping <= 80 ? Ok : Warn;
        var box = new Panel { Bounds = new Rectangle(x, y, 28, 16), BackColor = Color.Transparent };
        box.Paint += (_, e) =>
        {
            for (var i = 0; i < 4; i++)
            {
                var h = 4 + i * 3;
                using var brush = new SolidBrush(i < lit ? color : Color.FromArgb(42, 42, 50));
                e.Graphics.FillRectangle(brush, i * 7, 16 - h, 4, h);
            }
        };
        return box;
    }
}
