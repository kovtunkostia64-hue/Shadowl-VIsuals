using System.Diagnostics;
using System.Drawing;
using System.Text;
using System.Windows.Forms;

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
    private readonly Label status = new();
    private readonly Button launch = new();
    private string? tlauncherPath;

    public LauncherForm()
    {
        Text = "Shadowl Visuals Launcher";
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(480, 300);
        MinimumSize = new Size(480, 300);
        BackColor = Color.FromArgb(17, 19, 27);
        ForeColor = Color.White;
        Font = new Font("Segoe UI", 10);
        
        var title = new Label {
            Text = "SHADOWL VISUALS",
            Font = new Font("Segoe UI Semibold", 21, FontStyle.Bold),
            ForeColor = Color.FromArgb(170, 140, 255),
            AutoSize = true,
            Location = new Point(32, 30)
        };
        var subtitle = new Label {
            Text = "Minecraft 1.21.11 • Fabric • TLauncher",
            ForeColor = Color.Gainsboro,
            AutoSize = true,
            Location = new Point(35, 78)
        };
        status.Text = "TLauncher не выбран. Нажми «Выбрать TLauncher.exe».";
        status.ForeColor = Color.Silver;
        status.Location = new Point(35, 125);
        status.Size = new Size(410, 42);

        var browse = new Button {
            Text = "Выбрать TLauncher.exe",
            Location = new Point(35, 185),
            Size = new Size(190, 42),
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(43, 46, 61),
            ForeColor = Color.White
        };
        browse.FlatAppearance.BorderColor = Color.FromArgb(110, 90, 170);
        browse.Click += (_, _) => ChooseLauncher();

        launch.Text = "ЗАПУСТИТЬ";
        launch.Location = new Point(240, 185);
        launch.Size = new Size(190, 42);
        launch.FlatStyle = FlatStyle.Flat;
        launch.BackColor = Color.FromArgb(105, 75, 190);
        launch.ForeColor = Color.White;
        launch.Enabled = false;
        launch.Click += (_, _) => StartLauncher();

        var note = new Label {
            Text = "Сначала выбери в TLauncher профиль Fabric 1.21.11 с модом Shadowl Visuals.",
            ForeColor = Color.Gray,
            Font = new Font("Segoe UI", 8.5f),
            Location = new Point(35, 245),
            Size = new Size(410, 35)
        };
        Controls.AddRange([title, subtitle, status, browse, launch, note]);
        LoadSavedPath();
    }

    private string SettingsPath => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),
        "ShadowlVisuals", "launcher-path.txt");

    private void LoadSavedPath()
    {
        try
        {
            if (File.Exists(SettingsPath))
            {
                var saved = File.ReadAllText(SettingsPath, Encoding.UTF8).Trim();
                if (File.Exists(saved)) SetPath(saved);
            }
        }
        catch { /* The launcher remains usable if settings cannot be read. */ }
    }

    private void ChooseLauncher()
    {
        using var dialog = new OpenFileDialog {
            Title = "Выбери TLauncher.exe",
            Filter = "Программы (*.exe)|*.exe",
            CheckFileExists = true
        };
        if (dialog.ShowDialog(this) == DialogResult.OK) SetPath(dialog.FileName);
    }

    private void SetPath(string path)
    {
        tlauncherPath = path;
        status.Text = "Выбран: " + Path.GetFileName(path);
        launch.Enabled = true;
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(SettingsPath)!);
            File.WriteAllText(SettingsPath, path, Encoding.UTF8);
        }
        catch { /* Saving is optional. */ }
    }

    private void StartLauncher()
    {
        if (string.IsNullOrWhiteSpace(tlauncherPath) || !File.Exists(tlauncherPath))
        {
            MessageBox.Show(this, "Сначала выбери существующий TLauncher.exe.", "Shadowl Launcher",
                MessageBoxButtons.OK, MessageBoxIcon.Information);
            launch.Enabled = false;
            return;
        }

        try
        {
            Process.Start(new ProcessStartInfo {
                FileName = tlauncherPath,
                WorkingDirectory = Path.GetDirectoryName(tlauncherPath)!,
                UseShellExecute = true
            });
            status.Text = "TLauncher запущен. Выбери профиль Fabric 1.21.11.";
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, "Не удалось открыть TLauncher: " + ex.Message,
                "Ошибка запуска", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }
}
