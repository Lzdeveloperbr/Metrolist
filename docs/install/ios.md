# Install on iOS and iPadOS

## Requirements and download

Use iOS or iPadOS 15 or later. The widgets need 17. Get [`Lanfy.ipa`](https://github.com/Lzdeveloperbr/Metrolist/releases/download/iphone/Lanfy.ipa) from the [`iphone` release](https://github.com/Lzdeveloperbr/Metrolist/releases/tag/iphone), whose notes explain the installation in Portuguese ([IPHONE.md](../../IPHONE.md)). The [Lanfy iPhone workflow](../../.github/workflows/lanfy-iphone.yml) replaces that file. It signs the IPA ad hoc so sideloading tools keep its entitlements. Sign it for your device before installation.

## Sideloading

Follow your tool's setup and refresh instructions. Its OS support and signing limits can change:

- [AltStore Classic](https://faq.altstore.io/altstore-classic/how-to-install-altstore-windows), with [macOS setup](https://faq.altstore.io/altstore-classic/how-to-install-altstore-macos).
- [SideStore](https://docs.sidestore.io/docs/installation/prerequisites).
- [Sideloadly](https://sideloadly.io/faq.html).
- [BariStore](https://github.com/barismd/BariStore), which needs iOS 27 but no computer. [`IPHONE.md`](../../IPHONE.md) has the links that open it on Lanfy.
- [TrollStore](https://github.com/opa334/TrollStore), only where its supported OS versions overlap this app's minimum.

Use the same signing account and resulting bundle ID for updates. Check the expiry shown by the tool and refresh before it expires. Refresh renews signing; download a new IPA separately to update Metrolist. Keep pairing files private.

To receive updates in AltStore or SideStore, add the source `https://github.com/Lzdeveloperbr/Metrolist/releases/download/iphone/lanfy-altstore.json`. Each iPhone build regenerates it. Lanfy also shows a notice once per new version, which it reads from the title of the `iphone` release, and opens the release page; it does not install anything.

## Signing and entitlements

The source bundle ID is `com.lzdeveloper.lanfy`. Tools may rewrite it. The Xcode project defines the app and a WidgetKit extension. Both use the app group `group.com.lzdeveloper.lanfy` to share playback state, playlists, recognition results and artwork. Re-sign both binaries with the same app group. Signing tools may rename the group, as SideStore does by appending the team ID; the app and the widget each read the renamed group from their embedded provisioning profile.

Lanfy does not request Associated Domains, because `metrolist.cc` only vouches for the original app, so HTTPS invitations open in the browser. `Info.plist` declares background audio and `metrolist`/`metrolist-auth` URL schemes. See [invitation delivery](../listen-together.md#invitation-links).

For provisioning errors, record the entitlement named by the tool. Use a signing profile that includes the app group entitlement; do not remove the widget, app group or frameworks to bypass signing failures.

## Verify, update and uninstall

Open the app, check its version, play audio, lock the device and test system controls. Verify sign-in after reopening. Check one manual signing refresh before relying on background refresh.

Export a [backup](README.md#before-updating-or-uninstalling), then install the newer verified IPA through the same tool/account/ID. Deleting the app removes local data. Follow the tool's uninstall instructions, including removal through TrollStore when applicable.

If installation succeeds but startup fails, report the app version, OS, device and signing tool. For expiry, pairing or provisioning failures, use the tool's support guide and retain its error log.
