# QUERY_ALL_PACKAGES declaration (Google Play)

Play Console → App content → Permissions declaration (Sensitive app permissions). Play asks for the app's core
functionality from a list of use cases, a description, and a video. Its review of this permission can take several weeks,
so submit it with the first production release.

**Core functionality:** the launcher (home screen) use case if the list has one. If it doesn't, the closest one, and the
description says "home screen launcher".

**Description to paste:**

> Portal is a home screen (launcher) for Android TV, chosen by the person as their TV's home app. Showing and opening the
> apps installed on the TV is its core function. The home screen lists every installed app, groups them and shows the ones
> used most. Search finds apps by name, and Settings lets the person hide, reorder or uninstall them. Portal also finds its
> own extensions among the installed apps (separate apps that add things to the home screen, such as the weather) by reading
> a declaration in each app's manifest. It can only see that declaration if it can see every installed app, not just the
> ones that can be launched. The list of apps never leaves the TV: it isn't sent anywhere, shared or used for ads.

**If review asks why a narrower `<queries>` isn't enough:** one for launchable TV apps would cover the app grid, but
extensions are found by the metadata in their manifests (`ExtensionRegistry`), and their package names can't be known in
advance, so Portal has to be able to see every installed app.

**Video (`fgs-videos/app-list.mp4`, 46 s):** Portal's home screen lists the installed apps and opens one (Play Store);
search finds Scenic Travel by name; Play Store is hidden from the home screen from its app menu (which also offers moving
and uninstalling); and Settings → Extensions lists the extensions found among the installed apps. Upload it to YouTube as
**Unlisted** and paste its link.
