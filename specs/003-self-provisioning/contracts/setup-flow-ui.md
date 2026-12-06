# Contract: "Set up without a computer" Flow

Entry: `NotDeviceOwnerCard` on the setup screen shows a second button, "Set up without a
computer", when `SDK_INT >= 30` and Bastion is not device owner. It opens
`SelfProvisionActivity`. The existing adb command stays on the card.

| Step | Screen shows | Actions |
|------|--------------|---------|
| Prepare | Checklist with a live tick for each item: no accounts* · Wi-Fi connected · Developer options on · Wireless debugging on. Tip: allow "Wireless debugging on this network" if asked | Open Accounts / Wi-Fi / Developer options settings; "I'm ready" (disabled while Wi-Fi is off; asks for notification permission on 13+, posts the notification) |
| Pair | "Open Wireless debugging → Pair device with pairing code, then pull down the notification and type the code there. Don't close the pairing dialog." | Open Developer options; Cancel |
| Connect / Check / Provision | Progress with the current step name | Cancel |
| Done | "Bastion is now the device owner. You can turn off Wireless debugging and add your accounts back." | Continue → setup checklist |
| Failed | Failure message from the data model, the system message if Unknown | Fix-it shortcut; Try again; Cancel |

\*Bastion cannot list accounts before it connects. Prepare shows this item as a reminder;
the real check runs in Check.

Notification (channel "Setup", importance high): title "Enter pairing code", a
`RemoteInput` reply. After a reply it updates to "Pairing…", then "Paired, return to Bastion"
(tap opens the activity) or to the error with "Reply to try again". It is removed when the
session closes.
