Unicode true
!include "MUI2.nsh"
!include "LogicLib.nsh"
Name "Lisbook 1.0.0-rc.33"
OutFile "Lisbook-1.0.0-rc.33-x64-setup.exe"
InstallDir "$LOCALAPPDATA\Programs\Lisbook"
RequestExecutionLevel user
SetCompressor /SOLID lzma
VIProductVersion "1.0.0.33"
VIAddVersionKey "ProductName" "Lisbook"
VIAddVersionKey "FileDescription" "Lisbook Windows release candidate"
VIAddVersionKey "FileVersion" "1.0.0-rc.33"
!define MUI_ABORTWARNING
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_LICENSE "..\..\LICENSE"
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"
Section "Lisbook"
  SetShellVarContext current
  SetOutPath "$INSTDIR"
  File "..\src-tauri\target\release\lisbook.exe"
  File "..\..\LICENSE"
  File "..\frontend\vendor\PDFJS-LICENSE.txt"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateDirectory "$SMPROGRAMS\Lisbook"
  CreateShortcut "$SMPROGRAMS\Lisbook\Lisbook.lnk" "$INSTDIR\lisbook.exe"
  CreateShortcut "$SMPROGRAMS\Lisbook\Uninstall.lnk" "$INSTDIR\Uninstall.exe"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Lisbook" "DisplayName" "Lisbook"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Lisbook" "DisplayVersion" "1.0.0-rc.33"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Lisbook" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Lisbook" "InstallLocation" "$INSTDIR"
  WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Lisbook" "NoModify" 1
  WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Lisbook" "NoRepair" 1
SectionEnd
Section "Uninstall"
  SetShellVarContext current
  Delete "$SMPROGRAMS\Lisbook\Lisbook.lnk"
  Delete "$SMPROGRAMS\Lisbook\Uninstall.lnk"
  RMDir "$SMPROGRAMS\Lisbook"
  Delete "$INSTDIR\lisbook.exe"
  Delete "$INSTDIR\LICENSE"
  Delete "$INSTDIR\PDFJS-LICENSE.txt"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Lisbook"
  ; Do not delete AppData, registered folders, media, backups or metadata.
SectionEnd
