# Android Chat SDK

**Looking to add a Chat SDK to your Android mobile app?** Start with Crisp today and elevate your customer support with our Android Chat widget — Install it in just a few steps.

The Crisp Chat SDK allows you to add a chat widget to your Android mobile app, enabling your customers to engage with your brand and easily communicate with your team.
Just discovering Crisp and our SDK? You can [learn more about our Chat SDKs right here](https://crisp.chat/en/sdk/).

## Notice

> [!NOTE]
> The minimum Android version for the SDK is **Android 7** (API 24), with **Android System WebView 118** or later. Building with the SDK requires **compileSdk 36**, **Android Gradle Plugin 8.12** and **Kotlin 2.1.20**, or later.

## Kotlin documentation

Looking for the extensive Kotlin documentation? It is available [here](https://crisp-im.github.io/crisp-sdk-android/).

## Video Tutorial

[Introduction Video](https://www.youtube.com/watch?v=vb1F23uRkEo)

## Overview

The Crisp Android Chat SDK ships as a single library: [`im.crisp:crisp-sdk`](https://central.sonatype.com/artifact/im.crisp/crisp-sdk). The chat is a [component](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/index.html) that you place in your own UI, with Jetpack Compose, Views or Fragments, and includes audio messages and audio and video calls out of the box.

### Upgrading from 2.x

- The minimum version is now **Android 7** (API 24), and the SDK requires **compileSdk 36**, **Android Gradle Plugin 8.12**, **Kotlin 2.1.20** and **Android System WebView 118**, or later.
- `Crisp.configure` and `ChatActivity` are gone. The chat is now a [component](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/index.html) receiving its `websiteId` and optional `tokenId`, so there is nothing to initialize beforehand. See [Present the chat](#4-present-the-chat).
- The `im.crisp.client.external` package is replaced by `im.crisp.sdk.api`, `im.crisp.sdk.model` and `im.crisp.sdk.ui`.
- `Crisp` methods moved to two controllers: [`CrispSessionController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/index.html) sets the user and session data at any time, and [`CrispChatboxController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/index.html) drives a chat shown. See [Available APIs](#available-apis).
- `Crisp.setTokenID` becomes the `tokenId` of the component. On logout, reset the session of the user with their `tokenId`. See [Session continuity](#session-continuity).
- The **Multidex** and **FileProvider** installation steps are no longer needed. Remove the `${applicationId}.im.crisp.client.uploadfileprovider` authority and the `crisp_sdk_attachments` path from your own `FileProvider`, as well as `tools:replace="android:authorities"` if it was only there for Crisp.
- **Audio messages** and **Audio and Video calls** need permissions declared by your app. See [Update your AndroidManifest.xml](#2-update-your-androidmanifestxml).
- **Firebase Messaging** is now provided by your app, and `CrispNotificationService` moved to `im.crisp.sdk.api.notification`: update its declaration in your `AndroidManifest.xml`. `Crisp.enableNotifications` becomes `CrispNotifications.setEnabled`, and `CrispNotificationClient` methods move to `CrispNotifications`. See [Implement Push Notifications](#5-implement-push-notifications-optional).
- Some models and methods changed to match the Web and iOS SDKs: `Company.Employment(role, title)` has its order reversed and `role` is required, and `helpdesk.openArticle(locale, slug, title, category)` now takes the `locale` first.

The sessions saved by SDK 1.0.15 and above are restored once, in the first chat without `tokenId` loading their website, so that your users find their conversation after updating your app. Notification settings are migrated too.

> [!CAUTION]
> If your app logged users out without calling `Crisp.resetChatSession`, the restored session may be the one of a user who was logged in. If a user is logged out when your app updates, reset the session without `tokenId` once before showing the chat: `CrispSessionController(context, CrispConfig(websiteId = "YOUR_WEBSITE_ID")).session.reset()`.

The complete migration guide, with the mapping of each 2.x method, is available in the [Kotlin documentation](https://crisp-im.github.io/crisp-sdk-android/), and the full list of changes in the [release notes](https://github.com/crisp-im/crisp-sdk-android/releases/tag/v3.0.0).

## Installation

### 1. Install the Chat widget SDK to your Android mobile app

Add the Crisp Android Chat SDK to the dependencies of your module (app-level) `build.gradle.kts` file, with the [latest version](https://central.sonatype.com/artifact/im.crisp/crisp-sdk):

```kotlin
dependencies {
    implementation("im.crisp:crisp-sdk:3.0.0")
}
```

Or in a Groovy `build.gradle` file:

```groovy
dependencies {
    implementation 'im.crisp:crisp-sdk:3.0.0'
}
```

The SDK is published to Maven Central, with its sources and documentation, so that your IDE shows them.

### 2. Update your AndroidManifest.xml

> [!IMPORTANT]
> This step is optional. The SDK declares no permission that needs the consent of your users, so declare those of the features you want. Without them, these features are not available in the chat, and the SDK logs which permission is missing.

Add to your app's `AndroidManifest.xml`:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <!-- Audio messages, and audio/video calls with your operators -->
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />

    <!-- Video calls with your operators -->
    <uses-permission android:name="android.permission.CAMERA" />
    <!-- Otherwise declaring CAMERA hides your app from devices without camera on Google Play -->
    <uses-feature
        android:name="android.hardware.camera"
        android:required="false" />

</manifest>
```

* `RECORD_AUDIO` and `MODIFY_AUDIO_SETTINGS` — needed to record audio messages, and to make audio and video calls.
* `CAMERA` — needed to make video calls.

The chat asks your users for them when needed, explaining why. Your users can still send photos and videos taken with their camera app, which needs no permission, unless you declare `CAMERA`: Android then requires it, so the chat asks for it first.

### 3. Get your Website ID

Go to your [Crisp Dashboard](https://app.crisp.chat/), and copy your Website ID:

![Copy your Website ID](https://docs.crisp.chat/static/images/guides/content/chatbox-sdks/ios-sdk/copy-website-id.png)

> [!WARNING]
> While you are on your Crisp dashboard, please ensure that the **Lock the chatbox to website domain** setting has been disabled to avoid `Error starting chat` errors. This setting can be found in **Settings > Website Settings > Chatbox & Email Settings > Chatbox Security**.

There is nothing to configure at launch: the Website ID is given to the chat where it is presented.

To make the first chat show faster, you can start WebView up ahead of time from your `Application` subclass:

```kotlin
import android.app.Application
import im.crisp.sdk.api.Crisp

class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Crisp.preheat(this)
    }
}
```

### 4. Present the chat

In Jetpack Compose, present a `CrispBottomSheetModal`, a modal bottom sheet that can be swiped down to dismiss it:

```kotlin
import im.crisp.sdk.ui.CrispBottomSheetModal

@Composable
fun SupportButton() {
    var isChatPresented by rememberSaveable { mutableStateOf(false) }

    Button(onClick = { isChatPresented = true }) {
        Text("Show chat")
    }

    if (isChatPresented) {
        CrispBottomSheetModal(
            websiteId = "YOUR_WEBSITE_ID",
            onDismissRequest = { isChatPresented = false }
        )
    }
}
```

With Views or Fragments, `CrispChat.show` presents the same modal bottom sheet in one call, from a `FragmentActivity` (such as an `AppCompatActivity`) or a `FragmentManager`:

```kotlin
import im.crisp.sdk.ui.CrispChat

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.show_chat_button).setOnClickListener {
            CrispChat.show(activity = this, websiteId = "YOUR_WEBSITE_ID")
        }
    }
}
```

You can also embed the chat in your own layouts. Pick the [component](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/index.html) matching your UI toolkit:

* `CrispBottomSheetModal` — Compose, in a modal bottom sheet
* `CrispChatbox` — Compose, in your layout
* `CrispChat.show` — any toolkit with a `FragmentActivity`, in a modal bottom sheet, in one call
* `CrispBottomSheetDialogFragment` — Fragment, in a modal bottom sheet
* `CrispFragment` — Fragment, in your layout
* `CrispChatboxView` — View, in your layout

Each of them receives the `websiteId` and an optional `tokenId` the way its toolkit passes them: parameters in Compose, `app:crisp_sdk_website_id` and `app:crisp_sdk_token_id` attributes in XML, `newInstance` arguments for Fragments in code, and `load(CrispConfig)` for a View in code. Each chat can load its own website, and passing another `websiteId` or `tokenId` switches to it.

Components embedded in your layout need to know which of their edges are drawn behind the system bars, with [`EdgeToEdge`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-edge-to-edge/index.html): `ALL` when fullscreen, `BOTTOM` below a top app bar, `TOP` above a bottom navigation bar, and `NONE` (the default) between both, or if your `Activity` is not edge-to-edge. Modal bottom sheets handle it themselves. For example, in Compose below a top app bar:

```kotlin
Scaffold(topBar = { TopAppBar(title = { Text("Support") }) }) { innerPadding ->
    CrispChatbox(
        websiteId = "YOUR_WEBSITE_ID",
        modifier = Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding()),
        edgeToEdge = EdgeToEdge.BOTTOM
    )
}
```

Or in an XML layout, fullscreen:

```xml
<im.crisp.sdk.ui.CrispChatboxView
    android:id="@+id/chatbox_view"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    app:crisp_sdk_website_id="@string/crisp_website_id"
    app:crisp_sdk_edge_to_edge="all" />
```

The [Kotlin documentation](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/index.html) has an integration sample for each component, and the [test app](https://github.com/crisp-im/crisp-sdk-android/tree/master/app/src/main/java/im/crisp/catalog) tries all of them.

### 5. Implement Push Notifications (Optional)

Push notifications can be enabled to notify your users when they receive new messages in the Crisp chat, even when your app is in the background or closed. They are sent with [Firebase Cloud Messaging](https://firebase.google.com/docs/cloud-messaging/android/get-started) (FCM).

> [!IMPORTANT]
> Firebase Messaging is provided by your app: the SDK does not depend on it, and only uses it if your app does.

#### Prerequisites

1. Create a Firebase project and add it to your Android app, following the Firebase [Get started](https://firebase.google.com/docs/android/setup) guide. At the end of it, also add the following dependency to your module (app-level) `build.gradle.kts` file:

```kotlin
dependencies {
    implementation("com.google.firebase:firebase-messaging")
}
```

Your dependencies should declare at least `firebase-bom:34.18.0` and/or `firebase-messaging:25.1.2`.

2. Get your Firebase credentials:
  * Go to your Firebase **Project settings**
  * Go to the **Cloud Messaging** tab
  * In the **Firebase Cloud Messaging API (V1)** section, copy your **Sender ID (1)**, you will need it later

![Copy your Firebase Cloud Messaging Sender ID](https://docs.crisp.chat/static/images/guides/content/chatbox-sdks/android-sdk/notifications-1-firebase-1.png)

  * Go to the **Service accounts** tab
  * In the **Firebase Admin SDK** section, click on the **Generate new private key (2)** button and save it for later

![Generate and download your Firebase Admin private key](https://docs.crisp.chat/static/images/guides/content/chatbox-sdks/android-sdk/notifications-2-firebase-2.png)

#### 5.1 Enable Push Notifications in Crisp dashboard

Upload your key and configure push notifications in the Crisp web app:

* Go to your [Crisp Dashboard](https://app.crisp.chat/) and select your Workspace
* Go to **Settings > Chatbox Settings > Push Notifications**
* Under the **Firebase Cloud Messaging** section:
  * Enable the **Notify users using Android (3)** option
  * Paste the **Sender ID** you have copied previously into the **Project ID (4)** field
  * Select or drag the **Firebase Admin private key** file you have downloaded earlier in the **Certificate (5)** box
  * Click on the **Verify Credentials (6)** button

![Enable Push Notifications in Crisp dashboard](https://docs.crisp.chat/static/images/guides/content/chatbox-sdks/android-sdk/notifications-3-crisp-1.png)

Crisp will notify you that it is checking your FCM credentials in order to send notifications to your users.

![Crisp checking FCM Credentials](https://docs.crisp.chat/static/images/guides/content/chatbox-sdks/android-sdk/notifications-4-crisp-2.png)

If your FCM credentials are valid, Crisp will update the Push Notifications status to **live**.

![Crisp Notifications are live](https://raw.githubusercontent.com/crisp-im/crisp-sdk-android/refs/heads/master/.github/notifications-5-crisp-3.png)

#### 5.2 Implementation

##### Enabling Notifications

Notifications are disabled by default. Enable them for your website, at any time, for example from your `Application` subclass:

```kotlin
import im.crisp.sdk.api.notification.CrispNotifications

class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrispNotifications.setEnabled(this, "YOUR_WEBSITE_ID", true)
    }
}
```

The setting is saved, and the device is registered once a chat loads the website. See [setEnabled](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/set-enabled.html)

##### Receiving Notifications

If Crisp is your only use of FCM, declare `CrispNotificationService` in your `AndroidManifest.xml`:

```xml
<application>
    <service
        android:name="im.crisp.sdk.api.notification.CrispNotificationService"
        android:exported="false">
        <intent-filter>
            <action android:name="com.google.firebase.MESSAGING_EVENT" />
        </intent-filter>
    </service>
</application>
```

That's it: tapping a notification opens the chat in a modal bottom sheet, above the current screen of your app, or above its launcher `Activity` if it is not running.

Otherwise, pass them from your own `FirebaseMessagingService`, as described in [Identifying Crisp Notifications](#identifying-crisp-notifications).

> [!WARNING]
> The SDK logs an error if no `FirebaseMessagingService` is declared, as notifications will not be shown. It cannot tell if yours does not pass them.

##### Requesting Permission

By default, the chat prompts your users to enable notifications once they sent a message: with the notification permission on Android 13 and later, or in the notification settings of your app if they turned them off. The `POST_NOTIFICATIONS` permission is declared by `firebase-messaging`, so you do not have to.

The chat only prompts while notifications are not allowed, so if you'd rather [request permission](https://developer.android.com/develop/ui/views/notifications/notification-permission) yourself, do it before your users send a message:

```kotlin
private val requestNotificationPermission =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        // Handle the answer here.
    }

fun askForNotifications() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
```

##### Identifying Crisp Notifications

To determine if a received notification is from Crisp in your own `FirebaseMessagingService`, use the `isCrispNotification` method, and pass the identifier of the device to Crisp when it changes:

```kotlin
import im.crisp.sdk.api.notification.CrispNotifications

class MyMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (CrispNotifications.isCrispNotification(message)) {
            // Handle Crisp notification
            CrispNotifications.handleNotification(this, message)
        } else {
            // Handle other notifications
        }
    }

    // If your app registers with the Firebase installation ID
    // (firebase_messaging_installation_id_enabled meta-data)
    override fun onRegistered(installationId: String) {
        CrispNotifications.onRegistered(this, installationId)
    }

    // Otherwise, with the FCM registration token
    override fun onNewToken(token: String) {
        CrispNotifications.onNewToken(this, token)
    }
}
```

The device is registered with its FCM registration token, or with its [Firebase installation ID](https://firebase.google.com/docs/cloud-messaging/android/get-started#access-firebase-installation-id) if your app enables it. The SDK follows the choice of your app.

##### Handling Crisp Notifications

When a Crisp notification is received, the `handleNotification` method shows it. When tapped, it opens the chat in a modal bottom sheet by default.

To show the chat component of your choice instead, pass `opensChatbox = false` to `handleNotification`, or override it if your service extends `CrispNotificationService`:

```kotlin
class SupportNotificationService : CrispNotificationService() {
    override val opensChatbox = false
}
```

The notification then only opens your launcher `Activity` (or the `backStack` you pass), where `configFrom` gives the chat to show:

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    openCrispNotification(intent)
}

override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    openCrispNotification(intent)
}

private fun openCrispNotification(intent: Intent) {
    CrispNotifications.configFrom(this, intent)?.let { config ->
        CrispChat.show(this, config.websiteId, config.tokenId)
    }
}
```

`configFrom` returns `null` if the `Intent` does not come from a Crisp notification, or if the chat of its session cannot be shown anymore, for example if it was reset since.

> [!NOTE]
> Only the session a chat last loaded for each website is notified, so that the conversations of a user are never shown to another one using the same device. Learn more in the [Notifications documentation](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/index.html).

##### Customizing Crisp Notifications

Notifications are customizable as [Firebase ones](https://firebase.google.com/docs/cloud-messaging/android/get-started#edit-app-manifest), with the `default_notification_icon` and `default_notification_color` meta-data of your `AndroidManifest.xml`. By default, they show the Crisp icon in Crisp blue. They are shown in a channel per website, named "Crisp" by default, which you can name for all websites or for one:

```xml
<application>
    <meta-data
        android:name="com.google.firebase.messaging.default_notification_icon"
        android:resource="@drawable/ic_notification" />
    <meta-data
        android:name="com.google.firebase.messaging.default_notification_color"
        android:resource="@color/notification" />

    <meta-data
        android:name="im.crisp.sdk.notification.channel.default"
        android:resource="@string/support_notification_channel" />
    <meta-data
        android:name="im.crisp.sdk.notification.channel.YOUR_WEBSITE_ID"
        android:value="Sales" />
</application>
```

Notifications play the Crisp sound by default, which you can replace by adding your own `res/raw/crisp_chat_message_receive` (any audio format, for example `.ogg`). Android only applies the sound when it creates the notification channel, so a sound changed afterwards only applies on new installs.

## Session continuity

If your users log in to your app, you can bind their Crisp session to a token, so they find the same conversation on every device. A token is a private value known to your system, such as a user ID. Each user must have a different token.

There is no global token to set: pass the `tokenId` to the chat, and create the `CrispSessionController` with the same values.

```kotlin
// When the user logs in
val config = CrispConfig(websiteId = "YOUR_WEBSITE_ID", tokenId = "A_CUSTOM_ID")
val sessionController = CrispSessionController(context, config)
sessionController.user.setEmail(user.email)

// Then present the chat with the same token
CrispChat.show(activity = this, websiteId = "YOUR_WEBSITE_ID", tokenId = "A_CUSTOM_ID")

// When the user logs out
sessionController.session.reset() // 1. Unbind the session of the user, with their token
CrispChat.show(activity = this, websiteId = "YOUR_WEBSITE_ID") // 2. Present the chat without token
```

> [!CAUTION]
> On logout, reset the session of the user with their `tokenId` before dropping it. Resetting the session without `tokenId` does not affect theirs, whose notifications would keep being shown until a chat loads the website again.

Resetting the session doesn't delete the conversation on Crisp, it only unbinds the app from it. The conversation comes back when the user logs in again with the same token. Learn more about [session continuity](https://docs.crisp.chat/guides/chatbox-sdks/web-sdk/session-continuity/).

## Available APIs

##### Kotlin APIs

The extensive Kotlin documentation is available [here](https://crisp-im.github.io/crisp-sdk-android/).

Two controllers act on Crisp from your code:

* [`CrispSessionController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/index.html) sets the user and session data of a `websiteId` and `tokenId`, at any time, even with no chat shown. Its calls are saved, survive your app being killed, and are dispatched to the next chat loading that session.
* [`CrispChatboxController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/index.html) drives a chat shown: it reads its data, triggers its UI and notifies its events. Its calls wait until the chat is ready.

```kotlin
// At any time, e.g. once the user logged in
val sessionController = CrispSessionController(context, CrispConfig(websiteId = "YOUR_WEBSITE_ID", tokenId = "A_CUSTOM_ID"))

// In Compose, with the chat it drives
val chatboxController = rememberCrispChatboxController()
CrispChatbox(websiteId = "YOUR_WEBSITE_ID", tokenId = "A_CUSTOM_ID", controller = chatboxController)

// With Views and Fragments, from the component
val chatboxController = CrispChat.show(activity = this, websiteId = "YOUR_WEBSITE_ID").controller
```

[`CrispChatboxController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/index.html) methods are `suspend` functions, to call from a coroutine. From Java, or without a coroutine, each of them has a flavor taking a callback: `controller.getUser().getEmail(email -> showEmail(email))`. To keep a controller across configuration changes, hold your own in a `ViewModel` and set it on the component.

###### Configuration

* [`CrispConfig(websiteId = "YOUR_WEBSITE_ID", tokenId = "A_CUSTOM_ID")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api/-crisp-config/index.html) — The website and optional `token_id` a chat loads, or a [`CrispSessionController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/index.html) acts on
* [`Crisp.preheat(context)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api/-crisp/preheat.html) — Starts WebView up ahead of time, so that the first chat shows faster
* [`Crisp.addLogger { priority, tag, message -> ... }`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api/-crisp/add-logger.html) — Receives the logs of the SDK instead of Logcat (also [`Crisp.removeLogger`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api/-crisp/remove-logger.html))
* [`Crisp.setLogLevel(Log.VERBOSE)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api/-crisp/set-log-level.html) — Sets the minimum priority of the logs (`Log.WARN` by default)
* [`Crisp.version`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api/-crisp/version.html) — Returns the version of the SDK

###### Presenting the chat

* [`CrispBottomSheetModal(websiteId = "YOUR_WEBSITE_ID", onDismissRequest = { ... })`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-bottom-sheet-modal.html) — The chat in a modal bottom sheet for Compose
* [`CrispChatbox(websiteId = "YOUR_WEBSITE_ID", edgeToEdge = EdgeToEdge.ALL)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-chatbox.html) — The chat in your layout for Compose
* [`CrispChat.show(activity = this, websiteId = "YOUR_WEBSITE_ID")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-chat/show.html) — Shows the chat in a modal bottom sheet, from a `FragmentActivity` or a `FragmentManager`
* [`CrispBottomSheetDialogFragment.newInstance(websiteId = "YOUR_WEBSITE_ID")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-bottom-sheet-dialog-fragment/index.html) — The chat in a modal bottom sheet for Fragments
* [`CrispFragment.newInstance(websiteId = "YOUR_WEBSITE_ID", edgeToEdge = EdgeToEdge.ALL)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-fragment/index.html) — The chat in your layout for Fragments
* [`CrispChatboxView(context).load(CrispConfig(websiteId = "YOUR_WEBSITE_ID"))`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-chatbox-view/index.html) — The chat in your layout for Views
* [`chatboxController.helpdesk.search()`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-helpdesk/search.html) — Opens the helpdesk
* [`chatboxController.helpdesk.openArticle(locale = "en", slug = "1h6ppad", title = null, category = null)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-helpdesk/open-article.html) — Opens a helpdesk article

###### User

* [`sessionController.user.setEmail("john.doe@gmail.com")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-user/set-email.html) — Sets user email
* [`sessionController.user.setEmail("john.doe@gmail.com", signature = "SHA256_SIGNATURE")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-user/set-email.html) — Sets user email with its signature to verify the user identity (as part of the [Identity Verification feature](https://docs.crisp.chat/guides/chatbox-sdks/web-sdk/identity-verification/); must be a valid `HMAC-SHA256` hex digest)
* [`sessionController.user.setNickname("John Doe")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-user/set-nickname.html) — Sets user name
* [`sessionController.user.setPhone("003370123456789")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-user/set-phone.html) — Sets user phone
* [`sessionController.user.setAvatar("https://example.com/avatar.jpg")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-user/set-avatar.html) — Sets user avatar
* [`sessionController.user.setCompany(Company(name = "Acme", url = null, description = null, employment = null, geolocation = null))`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-user/set-company.html) — Sets user [company](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.model/-company/index.html)
* [`chatboxController.user.getEmail()`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-user/get-email.html) — Gets user email (also [`getNickname`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-user/get-nickname.html), [`getPhone`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-user/get-phone.html), [`getAvatar`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-user/get-avatar.html) and [`getCompany`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-user/get-company.html))

###### Session

* [`sessionController.session.setData(mapOf("custom_key" to "custom_value", "custom_count" to 42, "custom_flag" to true))`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-session/set-data.html) — Sets session data (string, number or boolean values)
* [`chatboxController.session.getData("custom_key")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-session/get-data.html) — Gets session data
* [`sessionController.session.pushEvent("Signup", color = SessionEventColor.BLUE)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-session/push-event.html) — Pushes an event (with optional `data`)
* [`sessionController.session.setSegments(listOf("app", "premium"), overwrite = false)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-session/set-segments.html) — Sets session segments
* [`chatboxController.bot.runScenario("SCENARIO_ID")`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-bot/run-scenario.html) — Runs a Bot scenario
* [`chatboxController.session.getIdentifier()`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-session/get-identifier.html) — Returns the session identifier, once the session has loaded
* [`chatboxController.session.isOngoing()`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-session/is-ongoing.html) — Returns whether messages have been exchanged in the session
* [`sessionController.session.reset()`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/-session/reset.html) — Resets the session

###### Messages

* [`chatboxController.message.show(MessageContent.TextContent("Hello! How can we help?"))`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-message/show.html) — Shows a message as operator in the local chatbox

###### Callbacks

* [`chatboxController.addEventCallbacks(CrispEventCallbacks(onMessageReceived = { message -> ... }))`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/add-event-callbacks.html) — Adds callbacks for chatbox events: [`onChatOpened`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-event-callbacks/on-chat-opened.html), [`onChatClosed`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-event-callbacks/on-chat-closed.html), [`onMessageSent`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-event-callbacks/on-message-sent.html), [`onMessageReceived`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-event-callbacks/on-message-received.html) and [`onSessionLoaded`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-event-callbacks/on-session-loaded.html)
* [`chatboxController.removeEventCallbacks(callbacks)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/remove-event-callbacks.html) — Removes callbacks
* [`rememberCrispChatboxController(callbacks = CrispEventCallbacks(onChatOpened = { ... }))`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/remember-crisp-chatbox-controller.html) — Creates a controller with its callbacks in Compose

###### Notifications

* [`CrispNotifications.setEnabled(context, "YOUR_WEBSITE_ID", true)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/set-enabled.html) — Enables notifications for a website, or disables them (disabled by default, also [`isEnabled`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/is-enabled.html))
* [`CrispNotifications.isCrispNotification(message)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/is-crisp-notification.html) — Returns whether an FCM message is a Crisp notification
* [`CrispNotifications.handleNotification(context, message, backStack = null, opensChatbox = true)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/handle-notification.html) — Shows a Crisp notification, and returns whether it was shown
* [`CrispNotifications.onNewToken(context, token)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/on-new-token.html) — Passes the new FCM registration token of the device
* [`CrispNotifications.onRegistered(context, installationId)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/on-registered.html) — Passes the Firebase installation ID of the device
* [`CrispNotifications.configFrom(context, intent)`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/config-from.html) — Returns the [`CrispConfig`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api/-crisp-config/index.html) of the chat to show for a notification tapped (also [`isCrispIntent`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/is-crisp-intent.html))
* [`CrispNotifications.addListener { data -> ... }`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/add-listener.html) — Adds a listener notified of the notifications shown (also [`removeListener`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.notification/-crisp-notifications/remove-listener.html))

##### Important notes

> [!CAUTION]
> Calls to [`CrispSessionController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller/-crisp-session-controller/index.html) are dispatched right away to a chat ready with the same `websiteId` and `tokenId`. Otherwise, they are saved and dispatched to the next chat loading that session, before it becomes ready. Create it with the same values as the chat, otherwise its calls wait for a chat loading the other session.

> [!WARNING]
> Calls to [`CrispChatboxController`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/index.html) wait until its chat is ready. [`bot.runScenario`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-bot/run-scenario.html) and [`message.show`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.api.controller.chatbox/-crisp-chatbox-controller/-message/show.html) are made at most once: if the chat is reloaded before answering, they are not made again.

> [!WARNING]
> [`CrispChat.show`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-chat/show.html), [`CrispFragment`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-fragment/index.html) and [`CrispBottomSheetDialogFragment`](https://crisp-im.github.io/crisp-sdk-android/-crisp%20-s-d-k%20-android/im.crisp.sdk.ui/-crisp-bottom-sheet-dialog-fragment/index.html) create a default controller, which is lost when Android recreates them, for example on rotation, with its callbacks and pending calls. Register the callbacks on each creation of your `Activity`, or hold your own controller in a `ViewModel`.

## Examples of Crisp implementation on Android apps

If you are looking for real-world examples from our customers, we've got just what you need. Below is a hand-picked selection of Android apps which showcase how our chatbox integrates on Android devices.

* **[RunMotion Coach](https://play.google.com/store/apps/details?id=com.runmotion.android)** — is a running planner application to help meet your objectives
* **[Bibit](https://play.google.com/store/apps/details?id=com.bibit.bibitid)** — helps you take financial decisions and prepare investments
* **[Emma-app](https://play.google.com/store/apps/details?id=com.emmaprod)** — serves as a friendly budget management and financial companion
* **[Savvy Navvy](https://play.google.com/store/apps/details?id=com.savvy.navvy.android.app)** — acts as your own digital coral reef to prepare against the tides
