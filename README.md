# U-AVF 1.2 · 在 Android 上运行虚拟机

[简体中文](#简体中文) · [English](#english) · [Русский](#русский) · [上游发布](https://github.com/dt0-imsyu/U-AVF/releases)

## 简体中文

<img src="docs/screenshots/home.jpg" alt="U-AVF 首页上的 Ubuntu 和 Windows 工作区" width="100%">

U-AVF 使用 Android 虚拟化框架（AVF），无需 root 即可在 Android 平板上运行 **Ubuntu Desktop** 和 **Windows 11 ARM64（实验性支持）**。

上游针对 **联发科芯片**优化，在 **三星 Galaxy Tab S11（One UI 8.5）** 上开发和测试。其他采用 **Mali GPU** 的 ARM64 设备，包括部分 Google Tensor 设备，也可能运行，具体兼容性以实测为准。Ubuntu 和 Windows 可以同时安装，但一次只能运行一台虚拟机。

本仓库维护 **iPA2575 / Android 16（API 36）** 的兼容性测试。测试源码见 [`fix/android16-api36`](https://github.com/villager1314/U-AVF-iPA2575-port/tree/fix/android16-api36)。测试包可在[本仓库的 Releases](https://github.com/villager1314/U-AVF-iPA2575-port/releases)查看。test14 为已安装的 Windows 提供 V24 和 P5 启动模式选择。

### 快速开始

1. 下载适合你设备的 APK。设备需要运行 **Android 16 或更新版本**，配备 ARM64 处理器，并支持自定义 AVF 虚拟机。
2. 开启 **USB 调试**，将平板连接到装有 [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) 的电脑。以下命令使用本仓库 QA 测试包的包名。如果安装的是作者原版，请把包名换成 `com.example.winavf`。

   ```sh
   adb devices
   adb shell pm grant com.example.winavf.releaseqa android.permission.MANAGE_VIRTUAL_MACHINE
   adb shell pm grant com.example.winavf.releaseqa android.permission.USE_CUSTOM_VIRTUAL_MACHINE
   ```

首次启动时，U-AVF 会在设备上自动检查兼容性。如果检查失败，设备可能缺少所需功能。发送诊断报告是可选的，需要你同意。详见[隐私政策](docs/release-preparation/PRIVACY.md)。

### Ubuntu Desktop

1. 下载官方 [Ubuntu 24.04.5 Desktop ARM64 ISO](https://cdimage.ubuntu.com/ubuntu/releases/24.04/release/)。
2. 在 U-AVF 中进入 **系统 → 创建工作区 → Ubuntu**，选择 ISO 并设置虚拟磁盘大小。
3. 选择图形配置，安装 Ubuntu 后重启虚拟机。之后可从工作区启动 Ubuntu。

<img src="docs/screenshots/workspace-creation.jpg" alt="创建 Ubuntu 工作区并选择 ISO、桌面环境、图形模式和资源" width="100%">

<img src="docs/screenshots/starting-ubuntu.jpg" alt="Ubuntu 启动进度" width="100%">

<img src="docs/screenshots/ubuntu-desktop.jpg" alt="U-AVF 中运行的 Ubuntu 24.04.5 GNOME 桌面，分辨率为 1920×1200" width="100%">

视配置而定，最多可选三种图形模式：

- **GNOME X11 · VirGL / H.264**：默认推荐。
- **GNOME X11 · Mavk**：实验性图形模式。
- **KDE Plasma X11 · Mavk**：实验性图形模式，安装时需要联网下载 KDE 软件包。

如果想免安装试用 Ubuntu，可选择 **系统 → 临时 Live 会话**，并单独配置 CPU 和内存。

### Windows 11 ARM64

**Windows 目前的显示帧率约为 10–15 FPS。** 暂不支持音频输出，显示也仍不稳定。调整 Windows 的显示缩放可能导致画面消失。上游正在开发帧率和音频方面的更新。

1. 从 [Microsoft](https://www.microsoft.com/en-us/software-download/windows11arm64) 下载 Windows 11 ARM64 ISO。
2. 在 U-AVF 中进入 **系统 → 创建工作区 → Windows**，选好 ISO 后选择 **自动安装**。
3. 按屏幕提示完成安装。之后可从工作区启动 Windows。

上游测试过的 ISO 包括 **Windows 11 ARM64 26H2 英文版**和 **25H2 俄语版（构建号 26200.6584）**。其他镜像可能无法自动安装。

<img src="docs/screenshots/windows-installer.jpg" alt="WinPE 中的 Windows ARM64 自动安装画面" width="100%">

<img src="docs/screenshots/windows-desktop.jpg" alt="U-AVF 中的 Windows 11 ARM64 桌面" width="100%">

### 其他功能

U-AVF 支持触摸、鼠标和键盘输入，可选择捕获外接键盘的 Command 或 Windows 键等系统快捷键。设备支持时，可以调整虚拟机配置。诊断日志支持搜索、复制和导出。

界面支持英语、俄语、西班牙语、德语、简体中文和日语。

<img src="docs/screenshots/settings.jpg" alt="U-AVF 设置中的语言、主题、图标、镜像校验和隐私选项" width="100%">

### 已知问题

- **Ubuntu 安装**：最大化安装器窗口时可能明显变慢。安装完成后，常规桌面运行正常。
- **Mavk**：两种 Mavk 配置都处于实验阶段，部分应用可能无法打开或报错。
- **Ubuntu 应用中心**：图形问题可能导致界面显示异常或操作不稳定，仍可安装应用。

### 从源码构建

构建方法和依赖见 [android-app/README.md](android-app/README.md)。发布构建需要兼容的基础 APK。

卸载 U-AVF 或清除应用数据可能会删除虚拟磁盘。安装自定义构建时，建议使用独立的应用 ID，避免覆盖已有的发布版。

[许可证](LICENSE) · [许可范围](LICENSE_SCOPE.md) · [第三方组件](docs/release-preparation/THIRD_PARTY_COMPLIANCE.md) · [向上游报告问题](https://github.com/dt0-imsyu/U-AVF/issues)

---

## English

<img src="docs/screenshots/home.jpg" alt="U-AVF home screen with Ubuntu and Windows workspace cards" width="100%">

U-AVF runs **Ubuntu Desktop** and **Windows 11 ARM64 (experimental)** on Android tablets without root, using the Android Virtualization Framework (AVF).

U-AVF is optimized for **MediaTek chipsets** and is developed and tested on the **Samsung Galaxy Tab S11 (One UI 8.5)**. It may also work on other ARM64 devices with **Mali graphics**, including some Google Tensor devices, but compatibility is not guaranteed. You can install both Ubuntu and Windows, although only one virtual machine can run at a time.

### Getting started

1. Download the APK from [Releases](https://github.com/dt0-imsyu/U-AVF/releases). You need **Android 16 or later**, an ARM64 processor, and support for custom AVF virtual machines.
2. Enable **USB debugging** and connect your tablet to a computer with [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools). Run:

   ```sh
   adb devices
   adb shell pm grant com.example.winavf android.permission.MANAGE_VIRTUAL_MACHINE
   adb shell pm grant com.example.winavf android.permission.USE_CUSTOM_VIRTUAL_MACHINE
   ```

U-AVF **automatically checks compatibility** on first launch. If the check fails, your device may not support the required features.

The check runs on your device. Sending a diagnostic report is optional and requires your consent. Reports help us expand support to other devices, so we'd appreciate your test results.

See the [privacy policy](docs/release-preparation/PRIVACY.md) for details.

### Ubuntu Desktop

1. Download the official [Ubuntu 24.04.5 Desktop ARM64 ISO](https://cdimage.ubuntu.com/ubuntu/releases/24.04/release/).
2. In U-AVF, go to **Systems → Create workspace → Ubuntu**. Select the ISO and choose a disk size.
3. Choose a graphics profile, install Ubuntu, and restart the virtual machine. You can then launch Ubuntu from its workspace.

<img src="docs/screenshots/workspace-creation.jpg" alt="Creating an Ubuntu workspace: name, installer ISO, desktop environment, graphics session and resources" width="100%">

<img src="docs/screenshots/starting-ubuntu.jpg" alt="Starting Ubuntu progress card" width="100%">

<img src="docs/screenshots/ubuntu-desktop.jpg" alt="Ubuntu 24.04.5 GNOME desktop running in U-AVF at 1920x1200" width="100%">

Depending on your configuration, up to three graphics profiles may be available:

- **GNOME X11 · VirGL / H.264** — the recommended default.
- **GNOME X11 · Mavk** — experimental graphics mode.
- **KDE Plasma X11 · Mavk** — experimental; an internet connection is needed to download KDE packages during installation.

To try Ubuntu without installing it, go to **Systems → Temporary live session**. You can configure CPU and memory separately for the live session.

### Windows 11 ARM64

**Windows currently runs at a low frame rate (around 10–15 FPS).**

Audio output isn't available yet. Display output is still unstable: even changing the display scaling in Windows can cause the picture to disappear. An update to improve FPS and add sound is currently in development.

1. Download a Windows 11 ARM64 ISO from [Microsoft](https://www.microsoft.com/en-us/software-download/windows11arm64).
2. In U-AVF, go to **Systems → Create workspace → Windows**, select the ISO, and choose **Automatic installation**.
3. Follow the on-screen instructions. Once installed, you can start Windows from its workspace.

Tested ISOs: **Windows 11 ARM64 26H2 (English)** and **25H2 (Russian, build 26200.6584)**. Automatic installation may not work with other images.

<img src="docs/screenshots/windows-installer.jpg" alt="Automatic Windows installation applying the ARM64 image inside WinPE" width="100%">

<img src="docs/screenshots/windows-desktop.jpg" alt="Windows 11 ARM64 desktop running in U-AVF" width="100%">

### Other features

U-AVF supports touch, mouse and keyboard input, optional capture of system keyboard shortcuts (such as the Command or Windows key on an external keyboard), and guest configuration options where available. You can also search, copy and export diagnostic logs.

The interface is available in English, Russian, Spanish, German, Simplified Chinese and Japanese.

<img src="docs/screenshots/settings.jpg" alt="U-AVF settings: language, colour theme, app icon, image verification and privacy" width="100%">

### Known issues

- **Ubuntu installation:** The installer can become noticeably slow when its window is maximized. This is an installer issue; the regular desktop works normally after installation.
- **Mavk:** Both profiles are experimental. Many applications may fail to open or encounter errors.
- **Ubuntu App Center:** The store may display incorrectly or behave inconsistently because of graphics issues, but it can still install applications.

### Building from source

See [android-app/README.md](android-app/README.md) for build instructions and requirements. Release builds need a compatible base APK; this is not a standard one-command Android build.

**Be careful with custom builds.** Uninstalling U-AVF or clearing its app data may delete your virtual disks. We recommend installing custom builds as a separate app, with a different application ID, instead of updating the release version in place.

[Licenses](LICENSE) · [License scope](LICENSE_SCOPE.md) · [Third-party components](docs/release-preparation/THIRD_PARTY_COMPLIANCE.md) · [Report a bug](https://github.com/dt0-imsyu/U-AVF/issues)

[↑ English](#english) · [Русский](#русский)

---

## Русский

<img src="docs/screenshots/home.jpg" alt="Главный экран U-AVF с карточками Ubuntu и Windows" width="100%">

U-AVF запускает **Ubuntu Desktop** и **Windows 11 ARM64 (экспериментально)** на Android-планшете без root. Для этого используется Android Virtualization Framework (AVF).

U-AVF оптимизирован под **процессоры MediaTek** и разрабатывается и тестируется на **Samsung Galaxy Tab S11 (One UI 8.5)**. Он также может работать на других ARM64-устройствах с **графикой Mali**, включая некоторые устройства на Google Tensor, но совместимость не гарантируется. Ubuntu и Windows можно установить одновременно, но запускать — только по одной виртуальной машине.

### Первый запуск

1. Скачайте APK из раздела [Releases](https://github.com/dt0-imsyu/U-AVF/releases). Нужны **Android 16 или новее**, процессор ARM64 и поддержка пользовательских виртуальных машин AVF.
2. Включите **отладку по USB** и подключите планшет к компьютеру с [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools). Выполните команды:

   ```sh
   adb devices
   adb shell pm grant com.example.winavf android.permission.MANAGE_VIRTUAL_MACHINE
   adb shell pm grant com.example.winavf android.permission.USE_CUSTOM_VIRTUAL_MACHINE
   ```

После первого запуска U-AVF **автоматически проверит совместимость**. Если проверка не пройдена, устройство может не поддерживать нужные функции.

Проверка проходит на самом устройстве. Отправка диагностического отчёта необязательна и возможна только с вашего согласия. Отчёты помогают расширять поддержку других устройств, поэтому мы будем благодарны за ваши тесты.

Подробнее — в [политике конфиденциальности](docs/release-preparation/PRIVACY.md).

### Ubuntu Desktop

1. Скачайте официальный [ISO Ubuntu 24.04.5 Desktop ARM64](https://cdimage.ubuntu.com/ubuntu/releases/24.04/release/).
2. Откройте в U-AVF **Системы → Создать воркспейс → Ubuntu**. Выберите ISO и размер диска.
3. Выберите профиль графики, пройдите установку Ubuntu и перезапустите виртуальную машину. После этого Ubuntu можно запускать из своего воркспейса.

<img src="docs/screenshots/workspace-creation.jpg" alt="Создание воркспейса Ubuntu: имя, установочный ISO, окружение и ресурсы" width="100%">

<img src="docs/screenshots/starting-ubuntu.jpg" alt="Ход запуска Ubuntu" width="100%">

<img src="docs/screenshots/ubuntu-desktop.jpg" alt="Рабочий стол Ubuntu 24.04.5 GNOME в U-AVF с разрешением 1920x1200" width="100%">

В зависимости от выбранных параметров могут предлагаться три профиля:

- **GNOME X11 · VirGL / H.264** — основной, рекомендуемый вариант.
- **GNOME X11 · Mavk** — экспериментальный режим графики.
- **KDE Plasma X11 · Mavk** — экспериментальный вариант; для загрузки пакетов KDE во время установки нужен интернет.

Если хотите сначала попробовать Ubuntu без установки, откройте **Системы → Временная Live-сессия**. Для неё отдельно настраиваются процессор и память.

### Windows 11 ARM64

**Windows пока работает с низкой частотой кадров (около 10–15 FPS).**

Вывода звука пока нет. Вывод изображения пока нестабилен: даже изменение масштаба в настройках Windows может привести к пропаданию картинки. Сейчас идёт работа над обновлением Windows-режима, которое должно повысить FPS и добавить звук.

1. Скачайте ISO Windows 11 ARM64 с [сайта Microsoft](https://www.microsoft.com/en-us/software-download/windows11arm64).
2. В U-AVF откройте **Системы → Создать воркспейс → Windows**, выберите ISO и нажмите **Автоматическая установка**.
3. Следуйте инструкциям на экране. После установки Windows можно будет запускать из её воркспейса.

Проверенные ISO: **Windows 11 ARM64 26H2 (английский)** и **25H2 (русский, сборка 26200.6584)**. Другие образы могут не поддерживать автоматическую установку.

<img src="docs/screenshots/windows-installer.jpg" alt="Автоматическая установка Windows: применение образа ARM64 в WinPE" width="100%">

<img src="docs/screenshots/windows-desktop.jpg" alt="Рабочий стол Windows 11 ARM64 в U-AVF" width="100%">

### Другие возможности

Поддерживаются сенсорный ввод, мышь и клавиатура, дополнительный перехват системных сочетаний клавиш (например, Command или Windows на внешней клавиатуре) и изменение конфигурации гостевой системы, где это возможно. Нужные логи можно искать, копировать и экспортировать.

Интерфейс доступен на русском, английском, испанском, немецком, упрощённом китайском и японском.

<img src="docs/screenshots/settings.jpg" alt="Настройки U-AVF: язык, тема, иконка приложения, проверка образа и приватность" width="100%">

### Известные проблемы

- **Установка Ubuntu:** Окно установщика заметно тормозит при разворачивании на весь экран. Это проблема установщика; после установки обычный рабочий стол работает нормально.
- **Mavk:** Оба профиля экспериментальные. Многие приложения могут не открываться или работать с ошибками.
- **Магазин приложений Ubuntu:** Иногда отображается некорректно или нестабильно из-за особенностей вывода изображения, но приложения устанавливает.

### Сборка из исходников

Инструкция и зависимости находятся в [android-app/README.md](android-app/README.md). Для релизной сборки требуется совместимый базовый APK; обычной одной команды сборки Android-проекта недостаточно.

**Будьте аккуратны с собственными сборками.** Удаление U-AVF или очистка данных приложения могут удалить виртуальные диски. Рекомендуем устанавливать свои сборки как отдельное приложение с другим идентификатором пакета, а не поверх релизной версии.

[Лицензии](LICENSE) · [Подробности лицензирования](LICENSE_SCOPE.md) · [Сторонние компоненты](docs/release-preparation/THIRD_PARTY_COMPLIANCE.md) · [Сообщить об ошибке](https://github.com/dt0-imsyu/U-AVF/issues)

[English](#english) · [↑ Русский](#русский)
