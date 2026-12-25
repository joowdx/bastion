# Contract: KioskPolicy (internal seam)

Every device-policy call goes through this interface (constitution IV). UI, boot and recovery
code depend on it, never on `DevicePolicyManager` or Knox classes directly.

```kotlin
interface KioskPolicy {
    fun isDeviceOwner(): Boolean
    fun setLockTaskPackages(packages: List<String>)
    fun setLockTaskFeatures(flags: Int)
    fun setStatusBarDisabled(disabled: Boolean): Boolean
    fun setUserRestriction(key: String, enabled: Boolean)
    fun setCameraDisabled(disabled: Boolean)
    fun setStayOnWhilePluggedIn(enabled: Boolean)
    fun setPersistentHome(enabled: Boolean)   // Bastion's KioskHomeActivity as HOME
}

interface KnoxPolicy {
    val availability: KnoxAvailability       // NOT_SAMSUNG | NO_SDK | UNLICENSED | READY
    // operations defined after research R9
}
```

Implementations: `DpmKioskPolicy` (production), `FakeKioskPolicy` (unit tests, records calls).

Guarantees:

- `KioskController.apply(plan)` is idempotent: applying the same plan twice leaves the same
  device state.
- `KioskController.stop()` lifts every restriction that the active plan set, except the
  "always" one (`DISALLOW_SAFE_BOOT` when toggled on, FR-016b).
- A failure in one call is logged and does not stop the remaining calls.

# Contract: adb interface (external)

| Purpose | Command |
|---------|---------|
| Provision | `adb shell dpm set-device-owner com.bastion.kiosk/.admin.BastionAdminReceiver` |
| Recover (no PIN) | `adb shell am broadcast -a com.bastion.kiosk.action.RECOVER -n com.bastion.kiosk/.recovery.RecoveryReceiver` |
| Remove owner (debug builds only) | `adb shell dpm remove-active-admin com.bastion.kiosk/.admin.BastionAdminReceiver` |

`RECOVER` result: kiosk off, all restrictions lifted, PIN cleared, Bastion admin screen open.
If a running start or stop doesn't finish within a few seconds, the PIN is still cleared and the
log says that kiosk may still be on; send it again.
The receiver requires `android.permission.DUMP`, so only the adb shell can send it.
