package main

import (
	"encoding/base64"
	"encoding/binary"
	"errors"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"syscall"
	"time"
	"unicode/utf16"
	"unsafe"
)

const appURL = "https://profilx-access.onrender.com/app/"

func launchApplicationWindow() bool {
	browsers := []string{
		filepath.Join("Microsoft", "Edge", "Application", "msedge.exe"),
		filepath.Join("Google", "Chrome", "Application", "chrome.exe"),
	}
	for _, browser := range browsers {
		for _, variable := range []string{"ProgramFiles(x86)", "ProgramFiles", "ProgramW6432", "LOCALAPPDATA"} {
			base := os.Getenv(variable)
			if !filepath.IsAbs(base) {
				continue
			}
			executable := filepath.Join(base, browser)
			info, err := os.Stat(executable)
			if err != nil || !info.Mode().IsRegular() {
				continue
			}
			command := exec.Command(executable, "--app="+appURL)
			if command.Start() == nil {
				command.Process.Release()
				return true
			}
		}
	}
	return false
}

func openDefaultBrowser() bool {
	shell := syscall.NewLazyDLL("shell32.dll").NewProc("ShellExecuteW")
	open, _ := syscall.UTF16PtrFromString("open")
	url, _ := syscall.UTF16PtrFromString(appURL)
	result, _, _ := shell.Call(0, uintptr(unsafe.Pointer(open)), uintptr(unsafe.Pointer(url)), 0, 0, 1)
	return result > 32
}

func messageBox(message string, style uintptr) uintptr {
	dialog := syscall.NewLazyDLL("user32.dll").NewProc("MessageBoxW")
	title, _ := syscall.UTF16PtrFromString("OptiProfil")
	text, _ := syscall.UTF16PtrFromString(message)
	result, _, _ := dialog.Call(0, uintptr(unsafe.Pointer(text)), uintptr(unsafe.Pointer(title)), style)
	return result
}

func installedPath() (string, error) {
	local := os.Getenv("LOCALAPPDATA")
	if !filepath.IsAbs(local) {
		return "", errors.New("LocalAppData is unavailable")
	}
	return filepath.Join(local, "CanNurYapi", "ProfilX", "ProfilX.exe"), nil
}

func installedVersion(folder string) int {
	data, _ := os.ReadFile(filepath.Join(folder, "version.txt"))
	number, _ := strconv.Atoi(strings.TrimSpace(string(data)))
	return number
}

func start(path string, args ...string) error {
	command := exec.Command(path, args...)
	if err := command.Start(); err != nil {
		return err
	}
	command.Process.Release()
	return nil
}

func copyLauncher(source, destination string) error {
	input, err := os.Open(source)
	if err != nil {
		return err
	}
	defer input.Close()
	folder := filepath.Dir(destination)
	if err := os.MkdirAll(folder, 0700); err != nil {
		return err
	}
	output, err := os.CreateTemp(folder, "install-*.tmp")
	if err != nil {
		return err
	}
	defer os.Remove(output.Name())
	_, copyErr := io.Copy(output, input)
	closeErr := output.Close()
	if copyErr != nil {
		return copyErr
	}
	if closeErr != nil {
		return closeErr
	}
	// Windows can hold the previous executable open while its launcher exits.
	for attempt := 0; attempt < 25; attempt++ {
		err = os.Rename(output.Name(), destination)
		if err == nil {
			return os.WriteFile(filepath.Join(folder, "version.txt"), []byte(strconv.Itoa(localVersion())), 0600)
		}
		time.Sleep(120 * time.Millisecond)
	}
	return err
}

func desktopShortcut(destination string) error {
	systemRoot := os.Getenv("SystemRoot")
	if !filepath.IsAbs(systemRoot) {
		return errors.New("Windows system path is unavailable")
	}
	powershell := filepath.Join(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe")
	script := `$ErrorActionPreference = 'Stop'
$desktop = [Environment]::GetFolderPath('DesktopDirectory')
$shell = New-Object -ComObject WScript.Shell
$link = $shell.CreateShortcut((Join-Path $desktop 'OptiProfil.lnk'))
$link.TargetPath = $env:PROFILX_LAUNCHER_PATH
$link.WorkingDirectory = Split-Path -Parent $env:PROFILX_LAUNCHER_PATH
$link.IconLocation = $env:PROFILX_LAUNCHER_PATH + ',0'
$link.Description = 'OptiProfil'
$link.Save()
$oldPath = Join-Path $desktop 'ProfilX.lnk'
if ((Test-Path -LiteralPath $oldPath -PathType Leaf) -and
    $shell.CreateShortcut($oldPath).TargetPath -ieq $env:PROFILX_LAUNCHER_PATH) {
    Remove-Item -LiteralPath $oldPath
}
`
	units := utf16.Encode([]rune(script))
	data := make([]byte, len(units)*2)
	for i, unit := range units {
		binary.LittleEndian.PutUint16(data[i*2:], unit)
	}
	command := exec.Command(powershell, "-NoLogo", "-NoProfile", "-NonInteractive", "-EncodedCommand", base64.StdEncoding.EncodeToString(data))
	command.Env = append(os.Environ(), "PROFILX_LAUNCHER_PATH="+destination)
	command.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	return command.Run()
}

func removeOldDownloads(folder string) {
	folder = filepath.Join(folder, "updates")
	entries, _ := os.ReadDir(folder)
	for _, entry := range entries {
		if entry.IsDir() || !strings.HasPrefix(entry.Name(), "ProfilX-") || !strings.HasSuffix(entry.Name(), ".exe") {
			continue
		}
		info, err := entry.Info()
		if err == nil && time.Since(info.ModTime()) > 24*time.Hour {
			os.Remove(filepath.Join(folder, entry.Name()))
		}
	}
}

func main() {
	source, sourceErr := os.Executable()
	destination, destinationErr := installedPath()
	if sourceErr == nil && destinationErr == nil {
		folder := filepath.Dir(destination)
		removeOldDownloads(folder)
		if !strings.EqualFold(source, destination) {
			if installedVersion(folder) >= localVersion() && start(destination) == nil {
				return
			}
			if err := copyLauncher(source, destination); err != nil {
				messageBox("OptiProfil kurulamadı. Uygulama açılmaya devam edecek.", 0x30)
			} else {
				if desktopShortcut(destination) != nil {
					messageBox("OptiProfil masaüstü kısayolu oluşturulamadı.", 0x30)
				}
				if start(destination) == nil {
					return
				}
			}
		}
		if info, err := latestRelease(); err == nil && info != nil {
			if confirmUpdate(info.Version) {
				path, err := downloadRelease(info, folder)
				if err == nil {
					err = start(path)
					if err != nil {
						os.Remove(path)
					}
				}
				if err == nil {
					return
				}
				messageBox("OptiProfil güncellemesi indirilemedi. Uygulamayı tekrar açarak yeniden deneyebilirsiniz.", 0x30)
			}
		}
	}
	if launchApplicationWindow() || openDefaultBrowser() {
		return
	}
	messageBox("OptiProfil açılamadı. İnternet tarayıcınızda şu adresi açın:\r\n"+appURL, 0x10)
}

// TaskDialog button IDs use values from the application. The fallback keeps
// the update available on Windows installations without the common controls.
func confirmUpdate(version string) bool {
	const updateButton = 100
	dialog := syscall.NewLazyDLL("comctl32.dll").NewProc("TaskDialogIndirect")
	title, _ := syscall.UTF16PtrFromString("OptiProfil")
	mainText, _ := syscall.UTF16PtrFromString("OptiProfil " + version + " hazır")
	update, _ := syscall.UTF16PtrFromString("Güncelle")
	later, _ := syscall.UTF16PtrFromString("Daha sonra")
	// The Windows SDK defines these two task dialog structs with byte packing.
	type button struct {
		id   [4]byte
		text [8]byte
	}
	putPointer := func(field []byte, pointer unsafe.Pointer) {
		binary.LittleEndian.PutUint64(field, uint64(uintptr(pointer)))
	}
	var buttons [2]button
	var pins runtime.Pinner
	defer pins.Unpin()
	pins.Pin(&buttons[0])
	pins.Pin(update)
	pins.Pin(later)
	pins.Pin(title)
	pins.Pin(mainText)
	binary.LittleEndian.PutUint32(buttons[0].id[:], updateButton)
	binary.LittleEndian.PutUint32(buttons[1].id[:], 101)
	putPointer(buttons[0].text[:], unsafe.Pointer(update))
	putPointer(buttons[1].text[:], unsafe.Pointer(later))
	var config struct {
		size                                                      [4]byte
		parent, instance                                          [8]byte
		flags, commonButtons                                      [4]byte
		title, icon, instruction, content                         [8]byte
		buttonCount                                               [4]byte
		buttons                                                   [8]byte
		defaultButton, radioCount                                 [4]byte
		radioButtons                                              [8]byte
		defaultRadio                                              [4]byte
		verification, expanded, expandedControl, collapsedControl [8]byte
		footerIcon, footer, callback, data                        [8]byte
		width                                                     [4]byte
	}
	binary.LittleEndian.PutUint32(config.size[:], uint32(unsafe.Sizeof(config)))
	binary.LittleEndian.PutUint32(config.flags[:], 8)
	binary.LittleEndian.PutUint32(config.buttonCount[:], uint32(len(buttons)))
	binary.LittleEndian.PutUint32(config.defaultButton[:], updateButton)
	putPointer(config.title[:], unsafe.Pointer(title))
	putPointer(config.instruction[:], unsafe.Pointer(mainText))
	putPointer(config.buttons[:], unsafe.Pointer(&buttons[0]))
	if dialog.Find() == nil {
		var choice int32
		status, _, _ := dialog.Call(uintptr(unsafe.Pointer(&config)), uintptr(unsafe.Pointer(&choice)), 0, 0)
		runtime.KeepAlive(title)
		runtime.KeepAlive(mainText)
		runtime.KeepAlive(buttons)
		runtime.KeepAlive(update)
		runtime.KeepAlive(later)
		if uint32(status) == 0 {
			return choice == updateButton
		}
	}
	return messageBox("OptiProfil "+version+" hazır. Güncellemek ister misiniz?", 0x24) == 6
}
