# RevJet SDK for Android

Display ads from RevJet, the advertising platform by [Innervate](https://www.innervate.com), in
View-based and Jetpack Compose apps. The SDK loads native and web-based (JavaScript) ads, tracks
impressions, clicks, and viewability, and passes your users' privacy choices to the ad server. Your
app stays in control of what happens when an ad is clicked.

Building for iOS? See [revjet-sdk-ios](https://github.com/RevJet/revjet-sdk-ios).

- [Requirements](#requirements)
- [Installation](#installation)
- [Quick start](#quick-start)
- [Native ads](#native-ads)
- [Handling clicks](#handling-clicks)
- [Layout](#layout)
- [Loading and state](#loading-and-state)
- [Options](#options)
- [Privacy and consent](#privacy-and-consent)
- [Viewability](#viewability)
- [Errors and debugging](#errors-and-debugging)
- [API reference](#api-reference)
- [Coming from the iOS SDK](#coming-from-the-ios-sdk)
- [Contributing](#contributing)

## Requirements

- Android 7.0 (API level 24) or later
- `compileSdk` 37 or later
- Kotlin 2.3 or later. If you use the Android Gradle Plugin's built-in Kotlin, you may need to set a
  newer Kotlin Gradle plugin version.
- JDK 17

Web-based ads also need an up-to-date Android System WebView. On devices with an outdated one, the
SDK reports `RevJetError.WebViewUnsupported` and doesn't show the ad. Native ads aren't affected.

## Installation

Add the RevJet Maven repository to `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://maven.innervate.com/releases") {
            content { includeGroup("com.revjet") }
        }
    }
}
```

Then add the dependency that matches your app to the module's `build.gradle.kts`:

```kotlin
dependencies {
    // View-based apps
    implementation("com.revjet:revjet-sdk:2.3.0")

    // Compose apps. Includes revjet-sdk.
    implementation("com.revjet:revjet-sdk-compose:2.3.0")
}
```

<details>
<summary>Groovy</summary>

`settings.gradle`:

```groovy
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven {
            url 'https://maven.innervate.com/releases'
            content { includeGroup 'com.revjet' }
        }
    }
}
```

`build.gradle`:

```groovy
dependencies {
    // View-based apps
    implementation 'com.revjet:revjet-sdk:2.3.0'

    // Compose apps. Includes revjet-sdk.
    implementation 'com.revjet:revjet-sdk-compose:2.3.0'
}
```

</details>

If your project declares repositories in the root `build.gradle(.kts)` under `allprojects`, add the
`maven` entry there instead.

The repository can't be browsed: opening its URL shows an error. For the available versions, see
[`maven-metadata.xml`](https://maven.innervate.com/releases/com/revjet/revjet-sdk/maven-metadata.xml).

<details>
<summary>Build from source</summary>

Building from source lets you read and step through the SDK. It requires the Android Gradle Plugin
and Kotlin versions listed in [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

Add the repository to your project, for example as a Git submodule:

```sh
git submodule add https://github.com/RevJet/revjet-sdk-android.git vendor/revjet-sdk-android
```

Include the modules in `settings.gradle.kts`:

```kotlin
include(":sdk")
project(":sdk").projectDir = file("vendor/revjet-sdk-android/sdk")

// Compose apps only
include(":sdk-compose")
project(":sdk-compose").projectDir = file("vendor/revjet-sdk-android/sdk-compose")
```

Then depend on them:

```kotlin
dependencies {
    implementation(project(":sdk"))
    implementation(project(":sdk-compose"))
}
```

</details>

### Permissions

The SDK's manifest declares the permissions it needs, so you don't have to add them:

| Permission | Used for |
| --- | --- |
| `INTERNET` | Loading ads and reporting events. |
| `ACCESS_NETWORK_STATE` | Retrying when the network returns, for tags created with `reloadsOnReachable`. |
| `com.google.android.gms.permission.AD_ID` | Reading the advertising identifier. |

If your app must not access the advertising identifier, remove the permission in your manifest. The
SDK then reports ad tracking as limited.

```xml
<uses-permission
    android:name="com.google.android.gms.permission.AD_ID"
    tools:node="remove" />
```

## Quick start

An ad is described by a `Tag`. Your Innervate account team provides the `tag`, `key`, and `plcId`
values. Creating a view for the tag loads the ad.

### Compose

```kotlin
@Composable
fun AdScreen() {
    val context = LocalContext.current
    val tag = remember {
        Tag(
            context = context,
            type = TagType.WEB_BASED,
            tag = "your_tag_id",
            key = "your_key",
            plcId = "your_placement_id",
            debugMode = DebugMode.EMULATE, // Remove for production
        )
    }

    DisposableEffect(tag) {
        onDispose { tag.destroy() }
    }

    RevJetTag(
        tag = tag,
        onClick = { url -> openDestination(context, url) },
        modifier = Modifier.fillMaxWidth().height(250.dp),
        onError = { error -> Log.w("Ads", "Ad error: ${error.message}", error) },
    )
}

fun openDestination(context: Context, url: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url))
    } catch (error: ActivityNotFoundException) {
        // No app on the device can open this URL
    }
}
```

### Views

```kotlin
class AdActivity : Activity(), RevJetTagViewListener {
    private lateinit var tag: Tag

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val container = FrameLayout(this)
        setContentView(container)

        tag = Tag(
            context = this,
            type = TagType.WEB_BASED,
            tag = "your_tag_id",
            key = "your_key",
            plcId = "your_placement_id",
            debugMode = DebugMode.EMULATE, // Remove for production
        )

        RevJetTagView(this, tag, listener = this)
            .mount(container, MountPreset.FillParent())
    }

    override fun onDestroy() {
        tag.destroy()
        super.onDestroy()
    }

    override fun onClick(view: RevJetTagView, url: Uri, tag: Tag) {
        openDestination(this, url)
    }

    override fun onError(view: RevJetTagView, error: Throwable, tag: Tag) {
        Log.w("Ads", "Ad error: ${error.message}", error)
    }
}
```

> [!IMPORTANT]
> - `DebugMode.EMULATE` keeps test traffic out of your production statistics. Use it during
>   development, and remove it before you release.
> - Call `tag.destroy()` when you no longer need a tag. Otherwise, its WebView stays in memory.
> - Use the SDK from the main thread. Callbacks are also delivered there.

The `sample` module contains complete View and Compose examples.

## Native ads

With a native tag (`TagType.NATIVE`), the SDK delivers the ad's content and your app draws it.

`NativeTagResponse.data` contains the campaign's fields as JSON. The fields depend on the campaign.

Native ads don't open their landing page on their own. Call `tag.goToLP()` when the user taps your
call to action; the URL to open is then delivered to `onClick`. See [Handling clicks](#handling-clicks).

### Compose

Draw the ad in `nativeContent`:

```kotlin
RevJetTag(
    tag = tag,
    onClick = { url -> openDestination(context, url) },
    nativeContent = { response -> MyNativeAd(tag, response) },
)

@Composable
fun MyNativeAd(tag: Tag, response: NativeTagResponse) {
    val fields = remember(response) { JSONObject(response.data).getJSONArray("personalization") }

    Column {
        Text(fields.getJSONObject(0).getString("value"))
        Button(onClick = { tag.goToLP() }) { Text("Learn more") }
    }
}
```

### Views

Return your view from the listener:

```kotlin
override fun onNativeResponse(view: RevJetTagView, response: NativeTagResponse, tag: Tag): View? =
    MyNativeAdView(this, response)
```

## Handling clicks

When a user clicks an ad, the SDK follows the click's redirects and delivers the final URL to
`onClick`. Your app decides how to open it.

### Show a loading state

Following redirects takes at least one network request. To give the user immediate feedback, use
`onClickStart`, which is called as soon as the SDK accepts a click:

```kotlin
RevJetTag(
    tag = tag,
    onClickStart = { isOpening = true },
    onClick = { url ->
        isOpening = false
        openDestination(context, url)
    },
    onError = { isOpening = false },
)
```

With Views, override `RevJetTagViewListener.onClickStart`.

- Each `onClickStart` is followed by exactly one `onClick` or `onError`, unless you destroy the tag
  first.
- Taps on parts of the ad that aren't links don't trigger any callback.
- The SDK ignores further clicks until the current one finishes, so you don't need to block repeated
  taps.
- If a click takes longer than 10 seconds, it ends in `onError` with `RevJetError.ClickTimedOut`. To
  change the limit, call `RevJetSDK.setClickTimeoutMillis()`.
- Views and composables that are no longer on screen don't receive callbacks. If an ad can scroll out
  of view during a click, reset your loading state when it disappears.

### Destination URLs

The URL is usually a web page, but it can also be a Play Store link (`market://`), a deep link into
another app, or a `tel:`, `sms:`, or `mailto:` link. The device may have no app that can open it, so
handle `ActivityNotFoundException` as shown in [Quick start](#quick-start).

For security, the SDK reports the following to `onError` as `RevJetError.BlockedDestination` instead
of opening them:

- URLs, or redirects, that lead to a private or loopback network address
- `javascript:`, `file:`, `content:`, `data:`, `blob:`, `about:`, and `intent:` URLs

## Layout

### Views

`mount()` adds the ad view to a parent and positions it:

```kotlin
RevJetTagView(context, tag, listener = this)
    .mount(container, MountPreset.Bottom(Insets.of(16, 0, 16, 16)))
```

| Preset | Position | Follows the creative's height |
| --- | --- | --- |
| `MountPreset.FillParent(padding)` | Fills the parent | No |
| `MountPreset.Top(padding)` | Along the top edge | Yes |
| `MountPreset.Bottom(padding)` | Along the bottom edge | Yes |
| `MountPreset.Custom(layoutParams)` | Your own layout parameters | No |

Padding is optional. It is an `androidx.core.graphics.Insets`, in pixels.

### Compose

Size the ad with `modifier`.

### Dynamic height

Some creatives report the height they need. To resize the ad to match, create the tag with
`updateDynamicHeight = true`. With Views, also use the `Top` or `Bottom` preset. In Compose, the
reported height replaces the height set by `modifier`.

In a scrolling container, a creative may report the height of its entire document. The SDK limits it
to the height of the window.

## Loading and state

A `Tag` is independent of the view that shows it. To load an ad before you show it, call `preload()`:

```kotlin
tag.preload(onLoad = { Log.d("Ads", "Ready to show") })
```

A view created for a preloaded tag shows the loaded ad instead of requesting another. To request a
new ad, call `reload()`.

A tag exposes its state as `StateFlow`. In Compose, read it with `collectAsStateWithLifecycle()`.

| Property | Description |
| --- | --- |
| `isLoading` | An ad is being loaded. |
| `isLoaded` | An ad has loaded. |
| `isClosedByUser` | The user closed the ad. |
| `responsiveHeight` | The height the creative requested, in dp, if `updateDynamicHeight` is on. |
| `nativeResponse` | The native ad to draw. Always `null` for web-based tags. |

## Options

Options configure how the ad server and the creative behave. Pass them when you create a tag:

```kotlin
Tag(
    context = context,
    type = TagType.WEB_BASED,
    tag = "your_tag_id",
    key = "your_key",
    options = listOf(Option.Responsive(true), Option.ImpBannerSize(300, 250)),
)
```

| Option | Sent as | Description |
| --- | --- | --- |
| `Option.ImpBannerSize(width, height)` | `_imp_banner_size` | The creative size to request. |
| `Option.Autoscale(enabled, mode)` | `autoscale`, `autoscale_mode` | Scales the creative to its container. The mode is `BEST_FIT`, `FIT_TO_WIDTH` (default), or `FIT_TO_HEIGHT`. |
| `Option.Autohide(enabled)` | `autohide` | Hides the ad slot when no creative is served. |
| `Option.Responsive(enabled)` | `responsive` | Lets the creative adapt to the size of its container. |
| `Option.ResponsiveHeight(dimension)` | `responsive_height` | How the height is determined: `FIXED`, `DYNAMIC`, or `FIT`. |
| `Option.ResponsiveWidth(dimension)` | `responsive_width` | How the width is determined: `FIXED`, `DYNAMIC`, or `FIT`. |
| `Option.AdaptiveSizes(sizes)` | `adaptive_sizes` | Sizes the ad server can choose from, such as `listOf("300x250", "320x50")`. |
| `Option.Delivery(method)` | `delivery_method` | The delivery format: `BANNER`. |
| `Option.InApp(value)` | `in_app` | Identifies your app to the ad server. |
| `Option.NoSession(enabled)` | `no_session` | Excludes the request from session tracking. |
| `Option.Content(value)` | `content` | Contextual content to pass to the creative. |
| `Option.CustomDomain(domain)` | – | Serves the ad from this domain instead of `ads.revjet.com`. |
| `Option.Custom(values)` | Each key | Any other option the ad server supports, such as `mapOf("tier" to OptionValue.of("gold"))`. |

To send your own request parameters to the ad server, use the tag's `customParameters` instead.

## Privacy and consent

### Consent management platforms

If your app uses a consent management platform (CMP) that supports the IAB standards, no code is
required. Before each ad request, the SDK reads the user's choices from the app's default shared
preferences and sends them to the ad server:

| Key | Sent as |
| --- | --- |
| `IABGPP_HDR_GppString`, `IABGPP_GppSID` | `gpp`, `gpp_sid` |
| `IABTCF_gdprApplies`, `IABTCF_TCString` | `gdpr=true`, `gdpr_consent` (only if GDPR applies) |
| `IABTCF_PurposeConsents`, `IABTCF_VendorConsents` | Not sent. Used to decide whether to send the advertising identifier. |
| `IABUSPrivacy_String` | `us_privacy` |

> [!IMPORTANT]
> For GDPR, add RevJet (vendor ID **759**) to your CMP's vendor list. Without consent for RevJet, the
> ad server doesn't set cookies or use personal data.

### Without a CMP

If you don't use a CMP, or yours doesn't store these keys, set the user's choices yourself:

```kotlin
// The user opted out of the sale or sharing of their personal information
RevJetSDK.setDoNotSell(true)

// Replaces the stored GPP string and section IDs. Pass null to use the stored values again.
RevJetSDK.setGPP(gppString, listOf(7))
```

### Child-directed apps (COPPA)

If your app is directed to children, enable COPPA mode before any tag loads, for example in
`Application.onCreate()`:

```kotlin
RevJetSDK.setCOPPACompliance(true)
```

The SDK then withholds the advertising identifier, reports ad tracking as limited, and tells the ad
server and the creative that the app is child-directed.

### How choices are applied

If several choices apply, the most restrictive one wins.

| User's choice | Effect |
| --- | --- |
| GDPR applies, without consent for RevJet | No cookies, no personal data |
| Opt-out in a GPP string (US National or a state section) or a US Privacy string | No cookies, no personal data |
| `setDoNotSell(true)` | No cookies, no personal data |
| COPPA mode | No cookies, no personal data |
| Opted out of personalized ads on the device | No personal data. Cookies may be used for frequency capping. |

The advertising identifier is sent (as `_aaid`) only if **all** of these are true:

- The user hasn't deleted it or opted out of personalized ads.
- COPPA mode is off.
- The user hasn't opted out through `setDoNotSell(true)` or a US Privacy string.
- Where GDPR applies, the user consented to purpose 1 and to RevJet.

GPP strings are decoded by the ad server, not on the device. If one contains an opt-out, the ad
server doesn't use the identifier.

### Overriding and reading the values

Values in a tag's `customParameters` replace the ones the SDK reads if they use the same names, such
as `gdpr`, `gdpr_consent`, or `gpp`.

Web-based creatives can read the user's choices from `window.MRAID_ENV`: `gpp`, `gppSid`,
`gdprApplies`, `tcString`, `usPrivacy`, and `doNotSell`.

## Viewability

The SDK measures how much of each ad the user can actually see. Areas that are off screen or covered
by other views don't count, and an ad isn't visible while its activity is paused. Dialogs shown over
the activity aren't detected.

- **Web-based ads** receive this information through the MRAID 3.0 `exposureChange` event.
- **Native ads** report viewability to the ad server: after at least half of the ad has been visible
  for 1 second in total, and again at 7.5, 15, 22.5, and 30 seconds. They also report when an ad has
  been out of view for 10 seconds.

### Friendly obstructions

Controls that must sit on top of an ad, such as a floating action button, reduce its measured
visibility. To exclude them, register them as friendly obstructions:

```kotlin
RevJetSDK.registerFriendlyObstruction(floatingActionButton)
```

This also covers the view's children. The SDK keeps only a weak reference, so you don't need to
unregister views that are removed. Register only controls that belong to your app: a registered view
still hides the ad from the user.

## Errors and debugging

`onError` receives a `RevJetError` for the cases below. For other failures, such as a lost connection
or an invalid response, it receives the underlying exception.

| Error | Cause |
| --- | --- |
| `InvalidConfiguration` | The tag or key is blank, or the custom domain isn't a valid host name. |
| `WebViewUnsupported` | The device's WebView is too old to show web-based ads safely. |
| `WebViewUnavailable` | The WebView couldn't be created, for example because it was being updated. |
| `WebViewRenderProcessGone` | The WebView's renderer crashed or was stopped by the system. Your app keeps running. Reload the tag to show an ad again. |
| `BlockedDestination` | The click led to a [URL the SDK doesn't allow](#destination-urls). |
| `NoRedirectURL` | The click's redirects couldn't be followed, for example because the device is offline. |
| `ClickTimedOut` | The click took longer than the time limit. |
| `InvalidLPFormat` | The native ad's landing page isn't a valid URL. |
| `NoClickURL` | The ad reported a click without a URL. |
| `TrackingEventDetailsUnavailable` | The ad reported a tracking event without its details. |

To write SDK activity to Logcat (tag `RevJetSDK`) and inspect web-based ads at `chrome://inspect`,
turn on debug mode:

```kotlin
RevJetSDK.setDebugEnabled(BuildConfig.DEBUG)
```

> [!WARNING]
> Debug mode makes every WebView in your app inspectable. Don't enable it in release builds.

## API reference

### `RevJetSDK`

| Member | Description |
| --- | --- |
| `version` | The SDK version. |
| `setDebugEnabled(enabled)` | Turns on debug logging and WebView inspection. |
| `setCOPPACompliance(enabled)` | Marks the app as child-directed. |
| `setDoNotSell(doNotSell)` | Records the user's opt-out of the sale or sharing of their data. |
| `setGPP(string, sectionIds)` | Sets the IAB GPP string and section IDs. |
| `setClickTimeoutMillis(milliseconds)` | Sets the time limit for a click. The default is 10,000. |
| `registerFriendlyObstruction(view)` | Excludes a view from viewability measurement. |
| `unregisterFriendlyObstruction(view)` | Includes a registered view again. |
| `clearFriendlyObstructions()` | Includes all registered views again. |

### `Tag`

```kotlin
Tag(
    context: Context,
    type: TagType,                         // NATIVE or WEB_BASED
    tag: String,
    key: String,
    plcId: String? = null,
    isScrollEnabled: Boolean = false,      // Allows scrolling inside web-based ads
    updateDynamicHeight: Boolean = false,  // Follows the height the creative requests
    reloadsOnReachable: Boolean = false,   // Retries when the network returns, if no ad has loaded
    debugMode: DebugMode? = null,
    options: List<Option> = emptyList(),
    customParameters: Map<String, String> = emptyMap(),
)
```

| Method | Description |
| --- | --- |
| `preload(onBeforeLoad, onLoad)` | Loads the ad before it is shown. |
| `reload()` | Loads a new ad. |
| `goToLP(url)` | Opens a native ad's landing page, or the URL you pass. |
| `goToLPEvent(eventTag)` | Tracks an event by ID, then opens the landing page. |
| `goToLPEventByName(eventName)` | Tracks an event by name, then opens the landing page. |
| `destroy()` | Releases the tag's WebView, requests, and timers. |

### Events

You can receive events through the Compose `RevJetTag`, a `RevJetTagViewListener`, or properties of
the `Tag` itself. If you use more than one, all of them are called.

| Event | Called when |
| --- | --- |
| `onBeforeLoad` | The ad is about to load. |
| `onLoad` | The ad has loaded. |
| `onClickStart` | A click was accepted, and its destination is being resolved. |
| `onClick` | The click's destination is ready to open. Required in `RevJetTag` and `RevJetTagViewListener`. |
| `onClose` | The ad was closed. |
| `onTrackingEvent` | The ad reported a tracking event. |
| `onError` | Loading or a click failed. |

## Coming from the iOS SDK

Both SDKs use the same configuration and report the same events. The main differences are:

| iOS | Android |
| --- | --- |
| `Tag(type:tag:key:...)` | `Tag(context, type, tag, key, ...)` |
| `.native`, `.webBased` | `TagType.NATIVE`, `TagType.WEB_BASED` |
| `@Published` properties | `StateFlow` properties |
| No equivalent | `Tag.destroy()` |
| `RevJetTagView(tag:delegate:)` | `RevJetTagView(context, tag, listener)` |
| `mountAdView(in:preset:)`, `ConstraintPreset` | `mount(into, preset)`, `MountPreset` |
| `RevJetTagViewDelegate` | `RevJetTagViewListener` |
| `revJetTagView(_:respondedWith:for:)` | `onNativeResponse(view, response, tag)` |
| `.withNativeTagContent { }` | `RevJetTag(..., nativeContent = { })` |
| `RevJetSDK.setClickTimeout(5)` | `RevJetSDK.setClickTimeoutMillis(5_000)` |
| App Tracking Transparency | `AD_ID` permission, declared by the SDK |

## Contributing

### Run the tests

```sh
./gradlew test                                    # Unit tests, offline
./gradlew :sdk:connectedDebugAndroidTest          # Instrumented tests for the SDK
./gradlew :sdk-compose:connectedDebugAndroidTest  # Instrumented tests for Compose
```

Instrumented tests load live ads, so they need a network connection and a device or emulator. Use an
emulator image with Google Play: on other images, WebView is usually outdated and the tests that
depend on it are skipped.

### Format the code

```sh
./gradlew ktlintFormat
```

## License

Available under the MIT license. See [LICENSE](LICENSE).
