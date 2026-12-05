# Android RC2 — physical acceptance
Use only original or synthetic media; do not use a production signing key for test builds.
1. Install debug APK on Android 8+ and recent Android 15/16. Confirm app opens with airplane mode enabled.
2. Create managed library in a new folder under Documents, verify Audiobooks/Ebooks/Courses/Videos/Documents/Inbox appear; repeat without deleting existing files.
3. Link existing folder, scan; add files manually and wait for refresh; cancel selection, revoke grant, remove SD card, reconnect. Missing roots stay in index until explicitly unlinked. Never select restricted Android/data or storage root.
4. Use native Library / Listen to play WAV, MP3, M4B, AAC and FLAC where supported. Test background, screen off, lock screen, notification, seek -15/+30, headphone removal, incoming call and resume position after stop/reopen.
5. Open local PDF, EPUB and video from Read. Verify compressed EPUB, document switching, malformed/oversized error and no upload.
6. Check landscape, keyboard, tablet width, screen reader, large font and Android system bars. Verify uninstall does not delete originals.
7. Production: authorized private keystore and protected environment, signature verification, install/upgrade smoke, review APK/AAB checksum. Debug signatures differ from release signatures; do not uninstall an existing app without backing up its app-private data.
Record device, Android/System WebView version and each pass/fail. No assumed physical-device acceptance.
