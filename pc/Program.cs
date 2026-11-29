using System.Diagnostics;
using System.Net.Http;
using System.Net.NetworkInformation;
using System.Reflection;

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

sealed class Desk : Form
{
    readonly Button power = new();
    readonly Label state = new();
    readonly Label ping = new();
    readonly System.Windows.Forms.Timer clock = new();
    DateTime since;
    bool busy;
    int tick;
    bool up;

    public Desk()
    {
        Text = "MAGGA VPN";
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(420, 640);
        BackColor = Color.FromArgb(5, 5, 5);
        ForeColor = Color.FromArgb(245, 245, 246);
        Font = new Font("Segoe UI", 11);

        Controls.Add(new Label
        {
            Text = "MAGGA",
            Bounds = new Rectangle(0, 40, 420, 40),
            TextAlign = ContentAlignment.MiddleCenter,
            Font = new Font("Segoe UI", 18, FontStyle.Bold),
            ForeColor = Color.White
        });
        power.SetBounds(130, 150, 160, 160);
        power.FlatStyle = FlatStyle.Flat;
        power.FlatAppearance.BorderSize = 0;
        power.BackColor = Color.FromArgb(26, 26, 32);
        power.Font = new Font("Segoe UI", 28, FontStyle.Bold);
        power.Click += async (_, _) => await Toggle();
        state.SetBounds(16, 340, 388, 36);
        state.TextAlign = ContentAlignment.MiddleCenter;
        var card = new Label
        {
            Text = "Казахстан\nАлматы",
            Bounds = new Rectangle(28, 410, 240, 52),
            ForeColor = Color.White
        };
        ping.SetBounds(250, 416, 140, 36);
        ping.TextAlign = ContentAlignment.MiddleRight;
        ping.ForeColor = Color.FromArgb(61, 220, 132);
        ping.Text = "—";
        Controls.Add(new Label
        {
            Text = "Настоящий WireGuard на сервер Алматы. Тот же ключ, что в телефоне: второе устройство выбьет первое.",
            Bounds = new Rectangle(28, 500, 364, 72),
            ForeColor = Color.FromArgb(141, 141, 152)
        });
        Controls.Add(power);
        Controls.Add(state);
        Controls.Add(card);
        Controls.Add(ping);
        Load += (_, _) =>
        {
            var path = new System.Drawing.Drawing2D.GraphicsPath();
            path.AddEllipse(0, 0, power.Width - 1, power.Height - 1);
            power.Region = new Region(path);
        };
        clock.Interval = 1000;
        clock.Tick += async (_, _) =>
        {
            if (Interlocked.Exchange(ref tick, 1) == 1) return;
            try
            {
                var snap = await Task.Run(() => (On: ServiceOn(), Ms: Probe()));
                up = snap.On;
                ping.Text = snap.Ms;
                ShowState();
            }
            finally { Interlocked.Exchange(ref tick, 0); }
        };
        clock.Start();
        ShowState();
    }

    void ShowState()
    {
        power.Text = busy ? "…" : up ? "✓" : "⏻";
        power.ForeColor = up ? Color.FromArgb(61, 220, 132) : Color.FromArgb(179, 136, 255);
        if (busy)
        {
            state.Text = "Подключение...";
            state.ForeColor = Color.FromArgb(255, 154, 60);
            return;
        }
        if (up)
        {
            if (since == default) since = DateTime.Now;
            state.Text = "Подключено · " + (DateTime.Now - since).ToString(@"hh\:mm\:ss");
            state.ForeColor = Color.FromArgb(61, 220, 132);
            return;
        }
        since = default;
        state.Text = "Нажми для подключения";
        state.ForeColor = Color.FromArgb(141, 141, 152);
    }

    async Task Toggle()
    {
        if (busy) return;
        busy = true;
        power.Enabled = false;
        ShowState();
        string? err = null;
        try
        {
            var was = up;
            err = await Task.Run(() => was ? Down() : Connect());
            up = ServiceOn();
            if (up) since = DateTime.Now;
        }
        catch (Exception ex) { err = ex.Message; }
        busy = false;
        power.Enabled = true;
        ShowState();
        if (!string.IsNullOrEmpty(err)) MessageBox.Show(this, err, "MAGGA");
    }

    static bool ServiceOn() => Query().Contains("RUNNING");

    static string Query()
    {
        var (_, log) = Exec(Path.Combine(Environment.SystemDirectory, "sc.exe"), "query", "WireGuardTunnel$almaty");
        return log;
    }

    static string Probe()
    {
        try
        {
            using var p = new Ping();
            var r = p.Send("195.210.47.36", 800);
            return r.Status == IPStatus.Success ? r.RoundtripTime + " ms" : "—";
        }
        catch { return "—"; }
    }

    static string? Connect()
    {
        var wg = EnsureWireGuard();
        if (!File.Exists(wg)) return "WireGuard не установился. Нужны интернет и права администратора.";
        var conf = WriteConf();
        Exec(wg, "/uninstalltunnelservice", "almaty");
        var (code, log) = Exec(wg, "/installtunnelservice", conf);
        if (code != 0) return "Туннель не поднялся.\n" + log;
        Exec(Path.Combine(Environment.SystemDirectory, "sc.exe"), "start", "WireGuardTunnel$almaty");
        return ServiceOn() ? null : "Служба туннеля не запустилась.";
    }

    static string? Down()
    {
        var wg = WgExe();
        if (File.Exists(wg)) Exec(wg, "/uninstalltunnelservice", "almaty");
        return null;
    }

    static string WgExe() => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "WireGuard", "wireguard.exe");

    static string EnsureWireGuard()
    {
        var wg = WgExe();
        if (File.Exists(wg)) return wg;
        var msi = Path.Combine(Path.GetTempPath(), "wireguard-amd64.msi");
        using var http = new HttpClient { Timeout = TimeSpan.FromMinutes(3) };
        File.WriteAllBytes(msi, http.GetByteArrayAsync("https://download.wireguard.com/windows-client/wireguard-amd64-latest.msi").GetAwaiter().GetResult());
        Exec(Path.Combine(Environment.SystemDirectory, "msiexec.exe"), "/i", msi, "/qn", "/norestart", "DO_NOT_LAUNCH=1");
        return WgExe();
    }

    static string WriteConf()
    {
        using var stream = Assembly.GetExecutingAssembly().GetManifestResourceStream("almaty.conf")
            ?? throw new InvalidOperationException("Конфиг сервера не вшит");
        var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "MAGGA");
        Directory.CreateDirectory(dir);
        var path = Path.Combine(dir, "almaty.conf");
        using var file = File.Create(path);
        stream.CopyTo(file);
        return path;
    }

    static (int code, string log) Exec(string file, params string[] args)
    {
        var info = new ProcessStartInfo(file)
        {
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true
        };
        foreach (var arg in args) info.ArgumentList.Add(arg);
        using var p = Process.Start(info)!;
        var log = p.StandardOutput.ReadToEnd() + p.StandardError.ReadToEnd();
        if (!p.WaitForExit(180000)) return (1, "слишком долго");
        return (p.ExitCode, log.Trim());
    }
}
