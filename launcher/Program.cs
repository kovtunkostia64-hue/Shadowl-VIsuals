using System.Diagnostics;
using System.Drawing;
using System.Net.Http;
using System.Text.Json;
using CmlLib.Core;
using CmlLib.Core.Auth.Microsoft;
using CmlLib.Core.ProcessBuilder;
using XboxAuthNet.Game.Msal;

namespace ShadowlLauncher;

internal static class Program
{
    [STAThread]
    private static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new LauncherForm());
    }
}

internal sealed class LauncherForm : Form
{
    private const string MinecraftVersion = "1.21.11";
    private const string MsalClientId = "499c8d36-be2a-4231-9ebd-ef291b7bb64c";

    private readonly Label status = new();
    private readonly Label accountLabel = new();
    private readonly Button loginButton = new();
    private readonly Button installButton = new();
    private readonly Button launchButton = new();
    private readonly ProgressBar progress = new();
    private readonly TextBox gameFolderBox = new();
    private readonly HttpClient http = new();
    private readonly string defaultGameFolder = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".minecraft");

    private JELoginHandler? loginHandler;
    private CmlLib.Core.Auth.MSession? session;
    private string? fabricLoaderVersion;

    public LauncherForm()
    {
        Text = "Shadowl Visuals";
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(620, 430);
        MinimumSize = new Size(620, 430);
        BackColor = Color.FromArgb(13, 15, 23);
        ForeColor = Color.White;
        Font = new Font("Segoe UI", 10);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;

        var header = new Panel { Dock = DockStyle.Top, Height = 112, BackColor = Color.FromArgb(20, 22, 34) };
        var title = new Label
        {
            Text = "SHADOWL",
            Font = new Font("Segoe UI", 28, FontStyle.Bold),
            ForeColor = Color.FromArgb(174, 143, 255),
            AutoSize = true,
            Location = new Point(28, 17)
        };
        var subtitle = new Label
        {
            Text = "VISUALS  /  MINECRAFT JAVA",
            Font = new Font("Segoe UI", 9, FontStyle.Bold),
            ForeColor = Color.Silver,
            AutoSize = true,
            Location = new Point(34, 69)
        };
        header.Controls.AddRange([title, subtitle]);

        var versionLabel = new Label
        {
            Text = "GAME VERSION",
            ForeColor = Color.FromArgb(174, 143, 255),
            Font = new Font("Segoe UI", 8, FontStyle.Bold),
            AutoSize = true,
            Location = new Point(32, 132)
        };
        var versionValue = new Label
        {
            Text = "Minecraft 1.21.11  •  Fabric",
            Font = new Font("Segoe UI Semibold", 13, FontStyle.Bold),
            AutoSize = true,
            Location = new Point(32, 153)
        };

        var folderLabel = new Label
        {
            Text = "ПАПКА ИГРЫ",
            ForeColor = Color.FromArgb(174, 143, 255),
            Font = new Font("Segoe UI", 8, FontStyle.Bold),
            AutoSize = true,
            Location = new Point(32, 203)
        };
        gameFolderBox.Location = new Point(32, 225);
        gameFolderBox.Size = new Size(455, 30);
        gameFolderBox.BackColor = Color.FromArgb(27, 30, 43);
        gameFolderBox.ForeColor = Color.White;
        gameFolderBox.BorderStyle = BorderStyle.FixedSingle;
        gameFolderBox.Text = defaultGameFolder;

        var browseButton = MakeButton("...", 496, 223, 88, 34, Color.FromArgb(48, 51, 68));
        browseButton.Click += (_, _) => ChooseGameFolder();

        accountLabel.Text = "Аккаунт: не выполнен вход";
        accountLabel.ForeColor = Color.Silver;
        accountLabel.Location = new Point(32, 273);
        accountLabel.Size = new Size(550, 24);

        loginButton.Text = "ВОЙТИ MICROSOFT";
        loginButton.Location = new Point(32, 310);
        loginButton.Size = new Size(172, 44);
        StyleButton(loginButton, Color.FromArgb(65, 55, 105));
        loginButton.Click += async (_, _) => await LoginAsync();

        installButton.Text = "УСТАНОВИТЬ FABRIC";
        installButton.Location = new Point(220, 310);
        installButton.Size = new Size(172, 44);
        StyleButton(installButton, Color.FromArgb(48, 51, 68));
        installButton.Click += async (_, _) => await InstallFabricAsync();

        launchButton.Text = "ЗАПУСТИТЬ";
        launchButton.Location = new Point(408, 310);
        launchButton.Size = new Size(176, 44);
        StyleButton(launchButton, Color.FromArgb(112, 78, 198));
        launchButton.Click += async (_, _) => await LaunchGameAsync();

        progress.Location = new Point(32, 370);
        progress.Size = new Size(552, 8);
        progress.Style = ProgressBarStyle.Marquee;
        progress.Visible = false;

        status.Text = "Готов. Войди через Microsoft и установи Fabric.";
        status.ForeColor = Color.Silver;
        status.Location = new Point(32, 389);
        status.Size = new Size(552, 28);

        Controls.AddRange([header, versionLabel, versionValue, folderLabel, gameFolderBox,
            browseButton, accountLabel, loginButton, installButton, launchButton, progress, status]);
    }

    private static Button MakeButton(string text, int x, int y, int width, int height, Color color)
    {
        var button = new Button { Text = text, Location = new Point(x, y), Size = new Size(width, height) };
        StyleButton(button, color);
        return button;
    }

    private static void StyleButton(Button button, Color color)
    {
        button.FlatStyle = FlatStyle.Flat;
        button.FlatAppearance.BorderColor = Color.FromArgb(104, 87, 160);
        button.BackColor = color;
        button.ForeColor = Color.White;
        button.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
        button.Cursor = Cursors.Hand;
    }

    private string GameFolder => gameFolderBox.Text.Trim();

    private void ChooseGameFolder()
    {
        using var dialog = new FolderBrowserDialog
        {
            Description = "Выбери папку .minecraft",
            SelectedPath = Directory.Exists(GameFolder) ? GameFolder : defaultGameFolder
        };
        if (dialog.ShowDialog(this) == DialogResult.OK)
            gameFolderBox.Text = dialog.SelectedPath;
    }

    private void SetBusy(bool busy, string message)
    {
        loginButton.Enabled = !busy;
        installButton.Enabled = !busy;
        launchButton.Enabled = !busy;
        progress.Visible = busy;
        status.Text = message;
        Application.DoEvents();
    }

    private async Task LoginAsync()
    {
        SetBusy(true, "Открываю официальную авторизацию Microsoft...");
        try
        {
            var app = await MsalClientHelper.BuildApplicationWithCache(MsalClientId);
            loginHandler ??= JELoginHandlerBuilder.BuildDefault();
            var authenticator = loginHandler.CreateAuthenticatorWithNewAccount();
            authenticator.AddMsalOAuth(app, msal => msal.Interactive());
            authenticator.AddXboxAuthForJE(xbox => xbox.Basic());
            authenticator.AddJEAuthenticator();
            session = await authenticator.ExecuteForLauncherAsync();
            accountLabel.Text = "Аккаунт: " + session.Username;
            SetBusy(false, "Вход выполнен. Можно устанавливать Fabric или запускать игру.");
        }
        catch (Exception ex)
        {
            SetBusy(false, "Не удалось войти.");
            MessageBox.Show(this, ex.Message, "Ошибка Microsoft Login", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }

    private async Task InstallFabricAsync()
    {
        if (string.IsNullOrWhiteSpace(GameFolder))
        {
            MessageBox.Show(this, "Укажи папку игры.", "Shadowl Launcher");
            return;
        }

        SetBusy(true, "Получаю официальный Fabric Installer...");
        try
        {
            Directory.CreateDirectory(GameFolder);
            using var installerJson = await http.GetStreamAsync("https://meta.fabricmc.net/v2/versions/installer");
            using var installerDoc = await JsonDocument.ParseAsync(installerJson);
            var installer = installerDoc.RootElement.EnumerateArray()
                .First(x => x.GetProperty("stable").GetBoolean());
            var installerUrl = installer.GetProperty("url").GetString()
                ?? throw new InvalidOperationException("Fabric Installer URL не найден.");

            using var loaderJson = await http.GetStreamAsync($"https://meta.fabricmc.net/v2/versions/loader/{MinecraftVersion}");
            using var loaderDoc = await JsonDocument.ParseAsync(loaderJson);
            var loader = loaderDoc.RootElement.EnumerateArray()
                .First(x => x.GetProperty("loader").GetProperty("stable").GetBoolean());
            fabricLoaderVersion = loader.GetProperty("loader").GetProperty("version").GetString()
                ?? throw new InvalidOperationException("Fabric Loader version не найден.");

            var installerPath = Path.Combine(Path.GetTempPath(), "shadowl-fabric-installer.jar");
            await using (var file = File.Create(installerPath))
            await using (var source = await http.GetStreamAsync(installerUrl))
                await source.CopyToAsync(file);

            SetBusy(true, $"Устанавливаю Fabric {fabricLoaderVersion} для Minecraft {MinecraftVersion}...");
            var start = new ProcessStartInfo
            {
                FileName = "java",
                WorkingDirectory = GameFolder,
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true
            };
            foreach (var arg in new[] { "-jar", installerPath, "client", "-dir", GameFolder,
                         "-mcversion", MinecraftVersion, "-loader", fabricLoaderVersion })
                start.ArgumentList.Add(arg);

            using var process = Process.Start(start) ?? throw new InvalidOperationException("Не удалось запустить Java.");
            var stdout = process.StandardOutput.ReadToEndAsync();
            var stderr = process.StandardError.ReadToEndAsync();
            await process.WaitForExitAsync();
            var output = await stdout;
            var error = await stderr;
            if (process.ExitCode != 0)
                throw new InvalidOperationException(string.IsNullOrWhiteSpace(error) ? output : error);

            SetBusy(false, $"Fabric установлен: {MinecraftVersion} / {fabricLoaderVersion}.");
        }
        catch (Exception ex)
        {
            SetBusy(false, "Установка Fabric не завершилась.");
            MessageBox.Show(this,
                "Проверь, что Java 21 установлена и доступна в PATH.\n\n" + ex.Message,
                "Ошибка установки Fabric", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }

    private async Task LaunchGameAsync()
    {
        if (session is null)
        {
            MessageBox.Show(this, "Сначала войди через Microsoft.", "Shadowl Launcher");
            return;
        }

        var loaderVersion = fabricLoaderVersion ?? FindInstalledFabricLoader();
        if (loaderVersion is null)
        {
            MessageBox.Show(this, "Сначала нажми «Установить Fabric».", "Shadowl Launcher");
            return;
        }

        SetBusy(true, "Подготавливаю Minecraft и загружаю необходимые файлы...");
        try
        {
            InstallBundledMod();
            var versionId = $"fabric-loader-{loaderVersion}-{MinecraftVersion}";
            var minecraftPath = new MinecraftPath(GameFolder);
            var launcher = new MinecraftLauncher(minecraftPath);
            var process = await launcher.InstallAndBuildProcessAsync(versionId, new MLaunchOption
            {
                Session = session,
                MaximumRamMb = 4096
            });
            process.Start();
            SetBusy(false, "Minecraft запущен. Shadowl Launcher можно закрыть.");
        }
        catch (Exception ex)
        {
            SetBusy(false, "Не удалось запустить Minecraft.");
            MessageBox.Show(this, ex.ToString(), "Ошибка запуска", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }

    private void InstallBundledMod()
    {
        var bundledMod = Path.Combine(AppContext.BaseDirectory, "shadowl-visuals.jar");
        if (!File.Exists(bundledMod))
            throw new FileNotFoundException("В сборке лаунчера нет shadowl-visuals.jar. Скачай полный артефакт Shadowl Launcher из GitHub Actions.", bundledMod);

        var modsFolder = Path.Combine(GameFolder, "mods");
        Directory.CreateDirectory(modsFolder);
        File.Copy(bundledMod, Path.Combine(modsFolder, "shadowl-visuals.jar"), true);
    }

    private string? FindInstalledFabricLoader()
    {
        try
        {
            var versions = Path.Combine(GameFolder, "versions");
            if (!Directory.Exists(versions)) return null;
            var prefix = $"fabric-loader-";
            var suffix = $"-{MinecraftVersion}";
            var directory = Directory.GetDirectories(versions)
                .Select(Path.GetFileName)
                .Where(name => name is not null && name.StartsWith(prefix, StringComparison.OrdinalIgnoreCase)
                    && name.EndsWith(suffix, StringComparison.OrdinalIgnoreCase))
                .OrderByDescending(name => name, StringComparer.OrdinalIgnoreCase)
                .FirstOrDefault();
            if (directory is null) return null;
            return directory[prefix.Length..^suffix.Length];
        }
        catch { return null; }
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing) http.Dispose();
        base.Dispose(disposing);
    }
}
