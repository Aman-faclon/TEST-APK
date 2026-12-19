# Android AI App Firewall — MVP 0.1.0

Kotlin / Jetpack Compose starter for Android 12+ (minSdk 31).

## Included
- Installed application inventory using PackageManager.
- Requested-permission listing and basic local rule-based explanations.
- Per-app selection for routing traffic into a user-consented `VpnService`.
- Foreground VPN notification and basic IPv4/IPv6 packet metadata observation.
- Clear UI distinction between Protected and Bypass.

## Critical enforcement limitation
On stock, non-rooted Android, `VpnService.Builder.addAllowedApplication()` routes only the listed applications through the VPN. Apps not listed bypass the VPN; they are **not blocked**. This starter therefore does not claim per-app internet blocking.

The VPN implementation is an educational scaffold, not a complete production VPN. It currently reads packets but does not forward them to the internet or return responses. As written, selected apps' traffic will not work normally while the tunnel is active. Do not use it as a daily firewall yet. A production implementation needs a correct bidirectional userspace network stack, DNS handling, IPv4/IPv6 support, MTU/fragmentation handling, reconnect behavior, leak protection, and thorough device testing.

## AI mode
The included intelligence is local and rule-based. It reports manifest permissions and selected VPN status. It does not upload data to a cloud AI service. Hybrid AI is intentionally not connected yet: add an explicit opt-in, a user-configured HTTPS endpoint, data minimization, and a clear preview/consent screen before any device or traffic data leaves the phone.

## Build
1. Open this folder in Android Studio (Hedgehog or newer).
2. Install Android SDK 35 and JDK 17.
3. Allow Gradle sync.
4. Run on an Android 12+ device.
5. Review the VPN consent prompt before starting protection.

## Permissions and privacy
`QUERY_ALL_PACKAGES` is included because the app's primary purpose is user-authorized inspection of installed apps. Google Play restricts this permission; Play distribution requires policy review and may require a narrower package-visibility design. Data stays on-device in this MVP. No packet payloads are persisted or uploaded.

## Root status
Root is not required for app inventory or VPN consent. Root detection/enhanced firewall enforcement is not implemented. Do not grant root access to an unknown binary.
