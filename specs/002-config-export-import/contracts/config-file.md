# Contract: Bastion configuration file, format 1

UTF-8 text, at most 64 KB. One `key=value` per line, split on the first `=`; surrounding
whitespace trimmed. Blank lines and lines starting with `#` are ignored. Unknown keys are
ignored; a repeated key is an error. Missing keys take the 001 default (shown below).

```text
# Bastion kiosk configuration. Contains the admin PIN hash: keep private.
format=1
mode=SINGLE_APP                       # SINGLE_APP | MULTI_APP            (default SINGLE_APP)
apps=com.example.menu,com.example.pay # comma list, order kept            (default empty)
full_screen=true                                                         # (default true)
status_bar=false                                                         # (default false)
boot_behavior=RESTORE_PREVIOUS        # ALWAYS_KIOSK | RESTORE_PREVIOUS | OFF
hardening.block_safe_boot=true                                           # (default true)
hardening.block_factory_reset=true                                       # (default true)
hardening.keep_screen_on=true                                            # (default true)
hardening.lock_volume=false
hardening.block_usb_transfer=false
hardening.block_app_installs=false
hardening.disable_camera=false
hardening.block_wifi_bluetooth_changes=false
hardening.grant_app_permissions=false
knox.hide_system_bars=true                                               # (default true)
knox.block_multi_window=true                                             # (default true)
knox.block_edge_and_task_manager=true                                    # (default true)
knox.block_power_off=false
pin_hash=<Base64 of 32 bytes>         # optional; all three pin_* or none
pin_salt=<Base64 of 16 bytes>
pin_iterations=120000                 # must equal PinHasher.ITERATIONS
```

Trailing `# ...` comments above are documentation only; the decoder does not strip inline
comments, so a written file has none.

Never written: plain PIN, Knox license key/status, kiosk active state, previous launcher, boot
counter, PIN attempt counters.

## Errors (shown to the admin)

| Case | Message |
|------|---------|
| > 64 KB | "This file is too large to be a Bastion configuration." |
| no valid `format` line / unreadable | "This is not a Bastion configuration file." |
| `format` > 1 | "This file needs a newer version of Bastion." |
| bad value / repeated key | "The setting “<key>” has a value Bastion does not recognise." |
| bad PIN fields | "The PIN in this file is damaged or from an unsupported version." |
