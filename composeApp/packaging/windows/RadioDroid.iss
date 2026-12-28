; RadioDroid Desktop Windows Installer (Inno Setup 6)
; Built via Gradle task :composeApp:packageWindowsInstaller

#ifndef AppVersion
  #define AppVersion "1.0.5"
#endif
#ifndef AppImageDir
  #error AppImageDir must be defined
#endif
#ifndef IconFile
  #error IconFile must be defined
#endif
#ifndef LicenseFile
  #error LicenseFile must be defined
#endif
#ifndef OutputDir
  #error OutputDir must be defined
#endif
#ifndef OutputBaseFilename
  #define OutputBaseFilename "RadioDroid-" + AppVersion + "-windows-x64-setup"
#endif

[Setup]
AppId={{4f607991-8a15-49b7-9a39-957281102b59}
AppName=RadioDroid
AppVersion={#AppVersion}
AppVerName=RadioDroid {#AppVersion}
AppPublisher=RadioDroid contributors (GPL-3.0)
DefaultDirName={autopf}\RadioDroid
DefaultGroupName=RadioDroid
AllowNoIcons=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog commandline
SetupIconFile={#IconFile}
UninstallDisplayIcon={app}\RadioDroid.exe
LicenseFile={#LicenseFile}
OutputDir={#OutputDir}
OutputBaseFilename={#OutputBaseFilename}
Compression=lzma2/normal
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#AppImageDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{#LicenseFile}"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
Name: "{group}\RadioDroid"; Filename: "{app}\RadioDroid.exe"
Name: "{group}\Uninstall RadioDroid"; Filename: "{uninstallexe}"
Name: "{autodesktop}\RadioDroid"; Filename: "{app}\RadioDroid.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\RadioDroid.exe"; Description: "{cm:LaunchProgram,RadioDroid}"; Flags: nowait postinstall skipifsilent
