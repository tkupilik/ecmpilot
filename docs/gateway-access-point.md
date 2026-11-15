# Gateway Wi-Fi access point

Open **Gateway → Wi-Fi access point** to enable or disable the gateway's own
network, change its network name and password, or enable **Turn off when connected
to Wi-Fi**. Tap **Save access point** to save the settings on the gateway.

The network name can contain up to 32 UTF-8 bytes. The password must contain
8–63 printable ASCII characters. Use **Show** to reveal it temporarily. The app
does not store this password in its connection profile or diagnostic log.

The access point is available under the gateway's existing fallback policy when
it cannot connect to a saved Wi-Fi network. Disabling it leaves Bluetooth
available. The settings can be changed through either the Wi-Fi or Bluetooth
connection already used by the app. Editing AP settings does not restart the
gateway, change saved home/work Wi-Fi networks, or wake the vehicle. If the phone
uses that access point, changing its name/password or disabling it disconnects
that Wi-Fi link; reconnect using the new credentials or the existing Bluetooth
fallback.

The phone still prefers Wi-Fi/UDP. It uses Bluetooth only when the gateway cannot
be reached on the network and keeps checking for UDP recovery in the background.
AP settings do not change that selection policy.

These controls require gateway firmware advertising `wifi_ap`. With older
firmware the app displays an update requirement instead of editable controls.
