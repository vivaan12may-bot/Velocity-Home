# VELOCITY — Project Progress

Last updated: 2026-12-21
Repository: https://github.com/vivaan12may-bot/Velocity-Home
Current branch: `feature/shared-device-control-all-profiles`

## Current task: Shared app intelligence and UI automation

**Goal:** Let all six VELOCITY AI profiles use one shared, screen-aware Android accessibility engine to complete bounded multi-step tasks inside installed apps instead of merely launching the app.

### Existing capability discovered
- [x] Android AccessibilityService `WatcherService` is already registered in the manifest and has screen-tree access.
- [x] Existing controls can read visible screen text, tap uniquely labelled controls, type into a uniquely focused non-password field, and scroll.
- [x] Existing one-shot phone intent interpreter supports opening apps, tapping, typing, and a dedicated YouTube workflow.
- [x] Accessibility service settings XML already requests window/content/scroll events and gesture support.

### Implemented on this branch
- [x] Added `Action.AppTask` to represent an app name and user goal.
- [x] Extended phone intent interpretation to recognise multi-step in-app tasks.
- [x] Added an offline-only next-step planner that receives the current visible accessibility text and returns one allow-listed action.
- [x] Added an iterative app workflow to `WatcherService`: launch app, wait for its window, observe screen, plan one action, execute, and re-observe.
- [x] Included visible hint text when resolving uniquely labelled controls.
- [x] Added safety boundaries: no sending/submitting, posting/publishing, sharing, deleting, purchases/payments/transfers, calls, credential access, or security-setting changes.
- [x] Documented the feature and its Android Accessibility requirement in README.

### Verification status
- [ ] Kotlin compilation and unit tests have not yet run on this branch.
- [ ] Android debug APK build has not yet passed.
- [ ] No device test has been performed.
- [ ] Instagram navigation has not yet been validated against the current Instagram UI/accessibility tree.
- [ ] Other app compatibility is not yet verified.

### Current implementation constraints / risks
- The planner uses the currently selected local specialist model, so the required offline model must be installed and usable.
- Automation depends on app-provided accessibility labels and visible text. Some screens/apps expose incomplete or changing accessibility trees.
- The current task loop is bounded to 16 successful actions and 24 retries per step.
- Typing is limited to a uniquely focused, enabled, non-password editable field.
- The feature deliberately stops before sending or publishing; the user reviews and performs consequential actions.
- Dedicated app adapters may be needed for screens that do not expose useful accessibility semantics.

### Next actions
- [ ] Review the branch diff and resolve any Kotlin/API issues.
- [ ] Add unit tests for action parsing/policy where testable without Android UI.
- [ ] Open a PR and run Android CI.
- [ ] Fix all build/test failures and verify a debug APK is produced.
- [ ] Device-test Instagram: open DMs, find a named conversation, and type a draft without sending.
- [ ] Test at least one additional app and verify safe stop/recovery behavior.
- [ ] Update this file after every meaningful implementation, test, workflow, artifact, or merge-state change.

## Related ongoing work
- Six independent offline wake-word models remain tracked separately in PR #12: https://github.com/vivaan12may-bot/Velocity-Home/pull/12
- PR #12 must not be merged until six model assets are generated, evaluated, packaged, and Android CI passes.
- This app-intelligence branch was created from `main` to keep the feature independently reviewable; it does not include the unmerged wake-model PR changes.

## Continuation instructions
Read this file, inspect the current branch/PR and latest Actions runs, then continue implementation without asking the user to repeat requirements. Keep verified and unverified status distinct. Do not claim universal app compatibility or successful device testing without evidence.


### Latest implementation update (2026-12-20)
- Added PR #13: https://github.com/vivaan12may-bot/Velocity-Home/pull/13 (draft, open, unmerged).
- Added a shared app-task action and connected it to the existing AccessibilityService.
- The app workflow now launches a uniquely matched installed app, waits for its active window, observes visible accessibility text, asks the selected local specialist model for one next action, then re-observes after a tap/type/scroll.
- Added a strict on-device step planner. Visible screen text is not sent to a remote model in this workflow.
- Added explicit submit-control blocking in addition to send/publish/share/delete/payment/call protections.
- README and this Progress.md describe the intended behaviour and limitations.
- No Android CI run, Kotlin compilation, unit test, APK artifact, or phone validation has yet been confirmed for PR #13. Do not call the feature complete.


### Latest implementation refinement (2026-12-20)
- App task text entry now stops immediately after typing and tells the user to review; the engine does not continue to another action after preparing a draft.
- The intent and step-planning prompts now require exact user-provided message text and forbid inventing a message when none was dictated.
- The tap policy explicitly blocks visible controls labelled as submit.
- PR #13 is no longer draft. Android workflow run `50657724421` is in progress; setup, Python regression tests, Java/Android SDK setup, Android package installation, and pinned llama.cpp restoration have passed. Unit tests and debug APK build are currently running.
- This run was triggered at PR creation; keep checking the actual PR head and ensure the final verification corresponds to the latest code.


### CI and safety re-check (2026-12-20)
- Added a hard stop after successful text entry: VELOCITY reports that the text was prepared and asks the user to review; it does not continue the workflow after typing.
- Tightened the intent prompts so missing message content is never invented; if no exact message was dictated, the workflow must ask instead of typing.
- Removed a duplicate `Action.AppTask` branch found during static diff review.
- Added the explicit submit-label block to the accessibility tap guard.
- PR #13 latest head: `eefe35dc2dd35df1f8a5b1da081a7f03bb416bb6`; PR is open, ready for review, and unmerged.
- Android CI runs are being triggered for successive commits. Latest run `50657908360` is queued; earlier runs `50657890362`, `50657870245`, `50657838722`, `50657819486`, and `50657768980` are in progress. The original run `50657724421` is also still in progress at the last poll. Final results must be checked against the latest head, not assumed from an older run.


### Workflow sequencing refinement (2026-12-20)
- Distinguished navigation/search text from final draft text. Search queries can be typed and the workflow can continue to the next visible screen; final draft text stops the workflow for user review.
- This is necessary for tasks such as searching an inbox for a conversation before entering the final message.
- Latest code commits: `bf880a7d03b9f42e29c52bf5b8859707493c38b2` (planner distinction) and `bb4fa442135ecf57b0cedae83902279d1349dcfa` (workflow behaviour).
- Android CI still needs to be rechecked against the latest head; older concurrent runs may not include these newest changes.


### Merge and CI result (2026-12-20)
- PR #13 (shared screen-aware app intelligence engine) was merged into `main`.
- Merge commit: `302a9d91bbfd4ea01aba946940a4866c12d15863`.
- The latest PR-head Android workflow run `50658008375` tested exact head `c5edca17b078781daa5ea6914f4757fc7adea13c` and completed successfully.
- Confirmed successful steps: legacy gateway regression tests, Android SDK/package setup, pinned llama.cpp restoration, Android unit tests + debug APK build, and APK artifact upload.
- APK artifact: `VELOCITY-debug-APK`, 35,298,425 bytes, SHA-256 `1d7abb4f63ebd5b64d81bf99626adbbcc95361324c3d6fde43eb15be1fa2d8c3`.
- Remaining validation: install and test on a real Android device, especially Instagram navigation and accessibility behaviour. No device test is claimed.
- PR #13 is merged; continue remaining phone validation from `main`.


### Compound app-message routing fix (2026-12-21)
- Reproduced the command-routing weakness in the current `Jarvis.ask` pipeline: `parseCommand` runs before the model-interpreted action, and its broad `OPEN_APP` matcher can consume a compound request as a simple app launch.
- Added a deterministic, bounded parser for explicit `open <app> and message/DM <recipient>: <exact text>` commands before the simple app-launch matcher.
- The parser creates `Action.AppTask` with the recipient and exact dictated message preserved in the goal; the existing app-task engine remains responsible for screen-aware navigation and draft-only typing.
- Added unit tests for colon and “saying” forms, including preservation of the final question mark, and retained the simple app-launch test.
- Pending: run Android unit tests and debug APK CI on this fix, inspect the workflow result, then phone-test Instagram accessibility navigation. This is not yet confirmed working on-device.

### Shared device-control foundation for all six AI profiles (2026-12-21)
- Started branch `feature/shared-device-control-all-profiles` from the compound-command routing fix branch, preserving that fix in the proposed stack.
- Added `DeviceCapabilityPolicy`: JARVIS, ULTRON, FRIDAY, EDITH, AVA and VISION share the same capability contract; their specialities affect reasoning/model selection, not device access.
- The shared contract currently names screen reading, app navigation/interactions, browser access, mail read/draft, calendar read/create, contacts, notifications and media controls.
- Added an execution-policy hook in `WatcherService` so app-task screen reading and interaction are checked against the shared profile policy.
- Added unit tests covering all six profiles, all declared capabilities, rejection of unknown profiles and confirmation requirements for consequential operations.
- Important: this is the shared access-policy foundation, not proof that every integration is implemented. Mail/calendar providers, OAuth-backed email access, browser workflows, runtime permission onboarding and per-app adapters remain to be built and verified. Android still enforces platform permissions and app-level restrictions.
- PR #14 compound-command routing fix has a successful Android CI run `50746773347` for head `9a9fd96dde00f645f023e23851b2c2147503af1b`; it remains unmerged pending the wider device-control work and phone validation.
- Pending for this branch: Android unit tests/debug APK CI, code review, then implement and test concrete service adapters before claiming full device control.
- Implemented the first concrete service adapter: `DeviceCalendar` reads upcoming Android Calendar events when READ_CALENDAR is granted and creates events only when the caller passes explicit user confirmation and WRITE_CALENDAR is granted. Added the corresponding manifest permissions. Runtime permission onboarding and UI/voice confirmation wiring remain required before end-to-end use.
- Added a Calendar access control to VELOCITY Settings. It requests Android READ_CALENDAR and WRITE_CALENDAR at runtime and reports the grant result; the adapter itself still fails closed when permission is absent.


### Calendar read task wiring (2026-12-21)
- Added deterministic calendar-read command parsing for natural requests such as “what's on my calendar?”, “show my calendar”, and “what events do I have tomorrow?”.
- Wired the action into the shared Jarvis execution dispatcher. It checks the active profile against the shared CALENDAR_READ capability and checks Android READ_CALENDAR permission before querying the provider.
- Calendar results are formatted locally on-device (up to 20 upcoming events); no event content is sent to an online model.
- Added parser unit tests for the supported command forms. Calendar event creation remains a separate pending integration because it needs an explicit confirmation flow before the provider insert.


### Reviewable email draft action (2026-12-21)
- Added a deterministic command for preparing an email draft to a specified email address with an explicit subject and body.
- Wired it to Android's mailto composer through ACTION_SENDTO. VELOCITY opens the user's configured mail app with the fields prefilled and explicitly reports that it has not sent the email; the user reviews and sends it manually.
- Enforced the shared MAIL_DRAFT capability for the active profile and added a parser test.
- This is draft handoff only, not inbox reading/search, OAuth integration, or automatic sending.


### Browser search action (2026-12-21)
- Added deterministic browser-search commands (for example, “search the web for …” and “google …”).
- The dispatcher enforces the shared BROWSER_ACCESS capability and opens an HTTPS search URL through Android ACTION_VIEW, handing navigation to the user's installed browser.
- Existing screen-aware AppTask remains the multi-step website interaction path; this addition does not claim universal browser automation or bypass site sign-in/permission boundaries.
- Added parser tests. Also added explicit success confirmations for the new calendar-read and email-draft actions; email drafts remain unsent until the user reviews and sends them.


### CI compile fix and review checkpoint (2026-12-21)
- The first full Android CI run for PR #15, run `50751770833`, reached Kotlin compilation and failed because `Jarvis.kt` imported `DateTimeFormatter` twice. The legacy gateway regression tests and Android setup steps passed; the APK upload was skipped because compilation failed.
- Removed the duplicate import with a full-file replacement. Fix commit: `daf0e647c01fc2ca4cbecb1db939f44c3bb0b18a`.
- The follow-up Android CI run `50753225380` is queued for the corrected branch head. Its result is not yet known.
- Static review confirms the compound Instagram-message parser appears once and is evaluated before the simple app-open parser. Parser tests cover both colon and “saying” forms.
- Remaining implementation gaps: mail inbox read/search and OAuth integration; calendar event creation command plus explicit user-confirmation UI; broader messaging/contact and browser task integrations. The current email feature prepares a draft only, calendar reads upcoming events only, and browser search opens a browser query.
- Do not merge PR #15 until the latest exact-head Android CI passes and the code review is complete. Phone testing remains required; Instagram has not been validated on the user's device.


### Email draft punctuation regression fix (2026-12-21)
- Latest PR #15 Android CI run `50753283581` completed with one failing unit test: `CommandsTest.emailDraftCommandsOpenAReviewableDraftAction`.
- Root cause: the general command matcher trimmed terminal punctuation before extracting the dictated email body, dropping the final period from `The build is ready.`.
- Fixed `parseCommand` to match against normalized text while extracting email subject/body from the original utterance, preserving punctuation exactly.
- Fix commit: `0de0d2d3e3f09fb5534bb46432505f9fb5e8d18e`.
- Pending: verify the new exact-head Android CI run, then continue reviewing remaining PR #15 integrations and update this checklist only from verified results.


### Reviewable calendar event creation command (2026-12-21)
- Added deterministic parsing for `create calendar event <title> on YYYY-MM-DD from HH:mm to HH:mm [at location]`.
- Rejects invalid dates/times, end times that are not after start, blank/oversized titles, and oversized locations.
- Routes the action through the shared `CALENDAR_CREATE` capability and checks Android `WRITE_CALENDAR` permission.
- Opens the Android calendar `ACTION_INSERT` composer prefilled with title, date, time and location. The user must review and tap Save; VELOCITY does not silently insert or publish an event.
- Added parser tests for a valid event, reversed time range and invalid date.
- Commits: `2d737110` (command model/parser/tests), `7ecf4adf` (calendar composer dispatch), `93f00166` (tests), `7369cef4` (parser syntax/regex correction).
- Pending: verify compilation and unit tests on the latest branch head; end-to-end runtime permission and phone validation remain outstanding.

### Accessibility permission onboarding (2026-12-21)
- Added a dedicated **Accessibility control** row to VELOCITY Settings.
- The row opens Android's Accessibility Settings directly, where the user can explicitly enable VELOCITY's AccessibilityService. This permission is required for screen reading, labelled UI taps, typing and scrolling in supported apps.
- This is a transparent settings handoff; VELOCITY does not silently enable or bypass Android's accessibility permission. App compatibility and actual service operation still require device testing.
- Change commit: `37844ea46c3c3cd07c43aa97c9b84ea9e1dd5e3f`.
- Pending: run Android unit tests and APK build against the updated PR #15 head and confirm the new Settings entry on a phone.


### Accessibility status visibility (2026-12-21)
- Refined the Accessibility control row to inspect Android's enabled-accessibility-services setting and display whether VELOCITY's `WatcherService` is currently enabled.
- When disabled, the row tells the user to open Android Accessibility Settings; when enabled, it identifies the screen-reading and supported app-control capabilities.
- The status is read from Android's settings state and is not treated as proof that every app exposes usable accessibility content. Device verification is still required.
- Change commit: `ace44089c07e4ac15cec032fd427e46e78aca04e`.
- Pending: validate Kotlin compilation and unit tests in CI for the updated PR #15 head.


### Accessibility settings source correction (2026-12-21)
- Corrected the Accessibility control row's Kotlin source formatting. The previous edit had inserted escaped newline characters into the source rather than real line breaks.
- The row and its status helper are now represented as normal Kotlin statements; no change to permission behaviour.
- Fix commit: `253916989aefd217a0425ca54dc1a951ff7d307a`.
- CI must validate this correction before the settings change is considered build-verified.


### Email inbox foreground handoff (2026-12-21)
- Added an explicit `open email inbox` / `show my mail inbox` / `check my email` command and a dedicated action.
- The action checks the shared `MAIL_READ` capability, then opens Android's installed email app through `CATEGORY_APP_EMAIL`. It does not request Gmail OAuth scopes, scrape provider databases, or access hidden mail.
- The user can then explicitly say `read screen`; the existing AccessibilityService returns only visible, non-editable, non-password screen text and keeps it on-device. This supports visible inbox content only and depends on the mail app's accessibility tree.
- Added parser tests for the supported inbox-opening phrases.
- Implementation commits: `ff0fe734` (action/parser), `44ca31cf` (dispatcher), `596bfd95` (tests).
- Kotlin source formatting corrections: `98313906`, `1071ca7b`, and `8202820a`. These fixed escaped newline characters introduced in the action/parser/confirmation insertions; CI must validate the final source.
- This is a safe foreground inbox handoff, not full Gmail API/OAuth integration, background inbox sync, attachment access, or provider-independent mail search. Those remain unimplemented.
- Pending: exact-head Android unit tests and APK build; then test with an installed email app and verify the screen-reading boundary on-device.


### PR scope and validation status refresh (2026-12-21)
- Updated PR #15's description to include the implemented Calendar, browser-search, email-draft, foreground inbox handoff, and permission-settings work, while clearly distinguishing foreground visible-screen reading from Gmail OAuth/API access.
- PR #16's exact-head workflow run `50757913747` completed successfully: unit tests, debug APK build and APK artifact upload all passed for head `039573f12c10077b40ee430b55fda9b1b62aa06d`.
- PR #15's email/permission implementation CI is still queued or running; the latest implementation-source run is `50759056357` (source commit `8202820a06019d642f89906908ae2a21b7d30f42`). Do not mark the PR #15 changes build-verified until this run completes successfully.


### Android CI temporary source cleanup fix (2026-12-21)
- The latest PR #15 workflow completed Android unit tests and APK assembly successfully, and uploaded the APK, but GitHub Actions then marked the job failed during `actions/checkout` post-job cleanup.
- Root cause: the workflow cloned pinned llama.cpp into `third_party/llama.cpp` inside the checkout. Checkout cleanup attempted submodule processing and reported that this temporary path had no matching `.gitmodules` entry.
- Added an unconditional cleanup step after the build to remove the temporary llama.cpp clone and its now-empty parent directory before checkout's post-job cleanup.
- Workflow fix commit: `4e72ca813711b377758c6d1fa253be7817915000`.
- Pending: rerun and confirm the full workflow concludes successfully, not merely that the build task succeeds.


### Sensitive-screen guard for model-planned app tasks (2026-12-21)
- Added a local conservative guard before app-task taps and typing. A harmless-looking control such as Continue/Next is refused when the visible screen indicates authentication, credentials, UPI/bank/card, payment, checkout, billing, or transfer flows.
- Consequential tap labels (send, submit, delete, purchase, pay, transfer, confirm, publish, call, etc.) remain blocked even on otherwise ordinary screens.
- Added unit tests for ordinary navigation, blocked action labels, benign labels on sensitive screens, typing restrictions, and blank targets.
- Implementation commits: `a56c682b` (WatcherService enforcement), `4a007976` (safety policy), `30dda566` (tests).
- This is a conservative text-based guard, not a guarantee against every custom or misleading UI. It does not replace user review or Android/app permission controls.
- Pending: run Android unit tests and APK build against the updated branch head; phone testing is still required for app-specific accessibility behaviour.


### Automatic dual-brain fallback for phone intent interpretation (2026-12-21)
- Fixed a routing gap in `PhoneIntentInterpreter`: when an OpenRouter key existed but the online request failed, returned an unregistered model, or produced an invalid response, intent interpretation previously returned no action instead of trying the selected specialist's offline model.
- Intent classification now accepts only the exact registered online model for the active specialist. If the online response is unavailable or rejected, it runs the same specialist's offline model. No cross-specialist model fallback is introduced.
- Extended `SpecialistOnlineReplyPolicy` with a shared reply-selection function and added unit tests for missing/invalid online responses and successful verified online responses.
- Implementation commits: `d482954a1ad20595c09d9b05d25ff75d469825f5` (intent routing), `3cc99a262921396e594009767beaae04d37ac114` (routing policy), `08998a6e919b4e4a827fb3f7cf24a7a9cacd02e0` (unit tests).
- Pending: exact-head Android CI on PR #15 and propagation into the synchronized screen-vision stack; no phone validation is claimed.


### Dual-brain inference efficiency correction (2026-12-21)
- Made the intent-interpreter offline fallback lazy. The previous helper accepted an already-computed offline reply, which meant the offline model would run even after a valid online response arrived.
- The online response is now validated first; offline inference runs only if the online response is missing, invalid, or from the wrong specialist model. This avoids unnecessary local model loading/inference and reduces latency and memory pressure.
- Added tests proving that a valid online response does not invoke offline inference and that an invalid online response does.
- Fix commits: `4222ee1a5fdc9544187f38384dea41f7442dd4f9`, `43a3efbfb41868e917c12b1aa1f9a7fae22f381d`, `46158429d99f7c6626fed3ecf34a3d30ba21dcec`.
- Pending: exact-head Android CI and propagation to the screen-vision branch.


### Safe YouTube and Instagram link handoff (2026-12-21)
- Added a deterministic `open/visit/go to <URL>` command for HTTPS YouTube and Instagram links, including `youtu.be`, mobile subdomains and Instagram short-link hosts.
- URLs are parsed and validated before opening: HTTPS only, no embedded user-info, standard port only, and an explicit YouTube/Instagram host allow-list. Unsupported or insecure URLs are refused by this command rather than misinterpreted as app names.
- Dispatch checks the shared BROWSER_ACCESS capability and hands the URL to Android `ACTION_VIEW`, allowing installed app links or the browser to handle it. VELOCITY does not bypass sign-in or app restrictions.
- Added parser tests for YouTube, Instagram, mobile YouTube, HTTP rejection and lookalike-domain rejection.
- Commits: `330bb407f58a953ec9f62c7a26286bfc461d3bd4` (parser/action), `59971264b6138ce91e642d1578c368ce16fcd7bc` (Android dispatch), `da17419de76f4a1c700b70940467bf43ce717293` (tests).
- Pending: exact-head CI and phone validation of Android App Links behaviour.


### YouTube and Instagram link parser hardening (2026-12-21)
- Corrected the raw-string URL matcher so whitespace and URL token boundaries use the intended regular-expression escapes.
- Hardened Android dispatch validation to accept HTTPS case-insensitively while enforcing only the default HTTPS port (or no explicit port), matching the parser's restrictions.
- Commits: `4156b224cab37da8bc7f58e55d1073eb0f3341cd`, `4396ad399deaa518716a320c89cf48fabdbde543`.
- Pending: exact-head CI and phone verification of Android App Links routing.


### Bound ULTRON web-search usage (2026-12-21)
- Capped the OpenRouter web-search server tool to at most one search call per ULTRON request, while retaining the five-result total limit.
- The model still decides whether a search is needed; this bounds search calls, context growth, latency and potential provider/tool charges.
- Added a unit assertion for the `max_uses=1` cap.
- Commits: `f19294082c4974a7eee4b9f9429f08c26ff1e60d` (request builder), `5e83fd8862cde0280673332becb56c7fd5d89648` (test).
- Pending: exact-head Android CI and screen-vision branch synchronization.


### Dual-brain architecture documentation refresh (2026-12-21)
- Corrected the architecture document's stale statement that the latest CI was green; it now distinguishes earlier successful builds from the current exact-head runs still in progress.
- Documented the ULTRON one-search-per-request / five-result cap and reiterated that online model calls are metered, not guaranteed free. Offline use remains available with no OpenRouter key configured.
- Updated the implementation checklist with the current parent and screen-vision commit/run identifiers.


### Repair llama.cpp submodule metadata for Actions cleanup (2026-12-21)
- CI logs confirmed `third_party/llama.cpp` is a Git gitlink pinned to `f6621d0ad3d8627b92c774de4f72971c376219a8`, but the repository had no `.gitmodules` file describing its URL.
- The build workflow's cleanup removed the temporary working directory, but checkout's post-job submodule cleanup still failed because the tracked gitlink had no URL mapping.
- Added the missing `.gitmodules` entry for `https://github.com/ggml-org/llama.cpp.git`. The workflow continues to explicitly checkout the same pinned commit and remove the temporary clone before post-job cleanup.
- Metadata commit: `186152ef0e940aea716a6e9fbce4c0bb50b6e4f9`.
- Pending: exact-head CI must confirm both Android tests/build and checkout cleanup now finish successfully.


### Calendar permission minimisation and denial recovery (2026-12-21)
- Removed the unnecessary `WRITE_CALENDAR` runtime-permission gate from event creation. VELOCITY uses Android's `ACTION_INSERT` calendar composer and the user reviews and saves the event in their calendar app; this handoff does not require VELOCITY to write directly to the Calendar provider.
- Settings now requests only `READ_CALENDAR`, which is required to list events. The permission result message distinguishes read permission from the reviewable event-draft handoff and explains how to recover after denial.
- The unused direct-provider `DeviceCalendar.createEvent` adapter remains permission-gated; it is not invoked by the current user-facing event-creation action.
- Commits: `1f06fd8385f0078fd506fe7b3e556f77147c6c46` (event handoff), `9d6e3df203f5b1b936ce81fe8b1ee6fba9eb740e` (permission UI).
- Pending: exact-head CI and phone validation of grant/deny flows.


### Universal screen vision and UI automation upgrade (2026-12-21)
- Created stacked branch `feature/universal-screen-vision` from `feature/shared-device-control-all-profiles`; the existing shared capability work remains its parent and `main` is untouched.
- Confirmed the existing `WatcherService` already reads the active app's visible accessibility tree and performs uniquely labelled taps, focused-field typing, and scrolling within a bounded task loop.
- Added `ScreenVision`, which requests an Android AccessibilityService screenshot only during an explicit app task and runs bundled ML Kit text recognition on-device.
- App-task planning now combines semantic accessibility text with screenshot OCR text, giving the offline planner a fallback for text rendered by custom-drawn controls that do not expose useful accessibility labels.
- The screenshot OCR path has a short timeout, keeps image/text data in process memory, and does not upload screen content.
- This is screen-text OCR plus semantic UI control, not general visual reasoning: it does not yet identify arbitrary icon-only buttons or safely tap by image coordinates. Android secure surfaces may refuse screenshots; app accessibility quality still varies.
- Pending: Android unit tests and debug APK CI on this exact branch head; inspect dependency/API compatibility and fix any build errors; add focused tests for OCR fallback handling where feasible; verify on the phone across at least two apps. No device test is claimed.


- Follow-up visual interaction work: OCR now retains ML Kit text-line bounding boxes. When the accessibility tree cannot resolve a requested visible label, the app-task loop captures the current screen, requires exactly one OCR text match, rejects labels associated with consequential actions, checks that the bounds are on-screen, and taps the centre through the existing AccessibilityService gesture API. The planner cannot invent coordinates.
- This remains text-labelled visual fallback, not arbitrary icon recognition. It can fail on image-only icons, low-contrast or animated content, rotated/secure screens, and apps that deny screenshot capture. No payment, send, publish, delete, call, or purchase label is allowed through this fallback.


- Added a conservative OCR tap safety gate and unit tests. It blocks sensitive action labels and also blocks a harmless-looking target when the overall screen OCR context indicates payment, banking, credentials, authentication, OTP, publishing, deletion, or other consequential actions.
- Updated the parent branch's Android workflow trigger to include PRs targeting `feature/shared-device-control-all-profiles`, so this stacked PR can receive the same Android unit-test and APK-build checks. A run on the updated head is still required.


### AndroidX build configuration fix (2026-12-21)
- PR #16 CI run `50757037860` failed at Gradle task `:app:checkDebugAarMetadata` before Kotlin compilation because the project explicitly had `android.useAndroidX=false`, while bundled ML Kit OCR brings AndroidX runtime dependencies.
- Changed `gradle.properties` to `android.useAndroidX=true`; retained the existing Gradle JVM memory setting.
- Fix commit: `eec34d9085ca9c5ca2299c61afb9febe910e885e` on `feature/universal-screen-vision`.
- This is a build-configuration correction, not a successful build result. A new exact-head Android CI run must still complete unit tests and APK packaging.
- PR #15 Android CI run `50757014386` was still running at the last check. No final result is claimed for it.
- Remaining non-phone work is still open: concrete mail inbox/OAuth integration, broader browser/app adapters and runtime permission/confirmation wiring; review of the screen-vision code and successful exact-head CI are also required. Only after those are complete should phone testing be the sole remaining item.


### OCR integration source correction (2026-12-21)
- Static source inspection after the AndroidX fix found that the OCR planner block in `WatcherService.kt` contained literal escaped newline sequences between Kotlin statements, introduced during the earlier patch.
- Rewrote the complete `WatcherService.kt` file through the GitHub contents API while changing that block to real Kotlin line breaks and proper newline escapes in the screen-context string.
- Fix commit: `2d0080f88096f8adadd18a1d68249d3035704467` on `feature/universal-screen-vision`.
- This correction has not yet been validated by a completed Kotlin compile; the next exact-head CI run must verify it.


### PR #16 validation description refresh (2026-12-21)
- Updated PR #16's validation section to replace the stale initial-run status with the two CI issues found and their corrections.
- The PR description now explicitly says reruns are in progress and no successful build is claimed; real-device testing remains outstanding.
- PR #16 remains open and stacked on PR #15. `main` remains untouched.


### Kotlin app-task planner compile fix (2026-12-21)
- Android CI run `50757397322` reached Kotlin compilation and failed with unresolved-reference diagnostics for the app-step planner result variable in `WatcherService.kt`.
- Renamed the captured planner result from `next` to `plannedStep` throughout the background-planner/UI-dispatch block to remove the ambiguous reference and keep the same action handling.
- Fix commit: `0ac5d396fc0dd7b549ce184da7c40d4ea2758d92` on `feature/universal-screen-vision`.
- This is not yet validated; a fresh Android CI run must compile the updated source and execute unit tests/build APK.
- Previous CI also exposed a missing submodule URL warning during checkout cleanup for `third_party/llama.cpp`; this did not cause the Kotlin compile failure and is being tracked separately.


### Shared-device branch CI result (2026-12-21)
- Android CI run `50757014386` completed successfully, including `:app:testDebugUnitTest`, `:app:assembleDebug`, and APK artifact upload for the shared-device-control PR branch.
- This confirms the parent/shared-device branch build at the tested commit; it does not validate the later screen-vision commits or make phone testing the only remaining task.
- Screen-vision CI run `50757439479` has passed setup and pinned llama.cpp restoration and is still executing unit tests/build at the last poll.


### Shared app-task safety guard carried into screen-vision branch (2026-12-21)
- Android CI run `50760222709` passed on the latest PR #15 head `6dd7529436943d23dde063b45852e6772c324cce`, including unit tests, debug APK assembly, cleanup and APK upload.
- Code review found the stacked screen-vision branch had not yet inherited the parent branch's sensitive-screen guard because its base was still an older parent commit.
- Carried the same `AppTaskSafety` guard and unit tests into the screen-vision branch. Model-planned taps now check both target label and visible accessibility screen context; typing is blocked on credential/payment/authentication screens. OCR fallback retains its separate conservative screen-context guard.
- Corrected a stale fallback caution string that accidentally referred to the variable name `plannedStep`.
- Implementation commits on PR #16 branch: `a39bbd348a15af4e5a48d3d832ed124a727edf51` (WatcherService integration), plus the guard and test commits recorded by the following file creations.
- Pending: exact-head PR #16 CI, resolve stacked-branch mergeability/base drift, and continue static review. Phone validation remains outstanding; no merge to `main`.


### Screenshot buffer lifetime correction (2026-12-21)
- Static review found that `ScreenVision` wrapped the screenshot `HardwareBuffer` and closed it before ML Kit finished using the derived bitmap.
- Updated the capture callback to copy the screenshot into an independent ARGB_8888 software bitmap while the hardware buffer is still open, then close the buffer and pass the copy to ML Kit.
- Fix commit: `f3d69af9429bba5709774fd163ad214ec3b0f25f`.
- Pending: exact-head Android CI must validate the screenshot path and the merged stacked branch; device validation remains outstanding.


### Android CI temporary source cleanup fix (2026-12-21)
- The latest PR #15 workflow completed Android unit tests and APK assembly successfully, and uploaded the APK, but GitHub Actions then marked the job failed during `actions/checkout` post-job cleanup.
- Root cause: the workflow cloned pinned llama.cpp into `third_party/llama.cpp` inside the checkout. Checkout cleanup attempted submodule processing and reported that this temporary path had no matching `.gitmodules` entry.
- Added an unconditional cleanup step after the build to remove the temporary llama.cpp clone and its now-empty parent directory before checkout's post-job cleanup.
- Workflow fix commit: `4e72ca813711b377758c6d1fa253be7817915000`.
- Pending: rerun and confirm the full workflow concludes successfully, not merely that the build task succeeds.


### Sensitive-screen guard for model-planned app tasks (2026-12-21)
- Added a local conservative guard before app-task taps and typing. A harmless-looking control such as Continue/Next is refused when the visible screen indicates authentication, credentials, UPI/bank/card, payment, checkout, billing, or transfer flows.
- Consequential tap labels (send, submit, delete, purchase, pay, transfer, confirm, publish, call, etc.) remain blocked even on otherwise ordinary screens.
- Added unit tests for ordinary navigation, blocked action labels, benign labels on sensitive screens, typing restrictions, and blank targets.
- Implementation commits: `a56c682b` (WatcherService enforcement), `4a007976` (safety policy), `30dda566` (tests).
- This is a conservative text-based guard, not a guarantee against every custom or misleading UI. It does not replace user review or Android/app permission controls.
- Pending: run Android unit tests and APK build against the updated branch head; phone testing is still required for app-specific accessibility behaviour.


### Stacked branch synchronization (2026-12-21)
- Synchronize screen-vision implementation onto the latest shared-device-control parent tree, retaining the current parent safety checks and Android workflow cleanup.
- Preserve OCR implementation, OCR safety tests, AndroidX dependency/configuration, and app-task safety integration.
- Exact-head Android CI is required after synchronization; no phone validation or merge to main is claimed.


### Shared specialist intent fallback propagated to screen-vision stack (2026-12-21)
- The parent branch now validates the registered online specialist response for intent classification and falls back to the same specialist's offline model when online inference is unavailable or invalid.
- This branch is synchronized to include that parent change along with OCR, sensitive-screen guards, and the Android workflow cleanup.
- Exact-head Android CI must validate this combined tree; phone validation remains outstanding.


### Declare Android screenshot capability for on-device OCR (2026-12-21)
- Official Android API documentation confirms that `AccessibilityService.takeScreenshot()` requires the accessibility-service metadata capability `android:canTakeScreenshot`.
- Static review found this capability was missing from `res/xml/watcher.xml`, which would prevent the OCR screenshot path from working even though the Kotlin API compiled.
- Added `android:canTakeScreenshot="true"` and updated the Android Accessibility Settings description to disclose that a visible screenshot may be captured for on-device OCR only during an explicitly requested app task. The service does not upload screen content to an AI provider.
- Pending: exact-head CI and target-phone verification. This permission is declared transparently and still requires the user to enable the AccessibilityService in Android Settings.


### Lazy dual-brain fallback propagated to screen-vision stack (2026-12-21)
- The shared parent now validates the selected specialist's online intent response and invokes the same specialist's offline model only when the online response is missing or invalid.
- This synchronized screen-vision branch includes the lazy fallback, the explicit Android screenshot capability declaration, the on-device OCR flow, and sensitive-screen safety checks.
- Exact-head Android CI and phone validation remain required; call takeover is intentionally outside this development scope.


### Social-link handoff propagated to screen-vision stack (2026-12-21)
- The shared parent now supports validated HTTPS YouTube and Instagram links through Android App Links, while rejecting insecure or lookalike domains.
- This screen-vision branch is synchronized to include that capability alongside OCR, screenshot permission disclosure, sensitive-screen checks, and online-first specialist fallback.
- Exact-head CI and phone validation remain required; call takeover is outside this work scope.


### ULTRON search cap propagated to screen-vision stack (2026-12-21)
- The shared parent now caps ULTRON's OpenRouter web-search tool at one search call and five total results per request.
- This branch is synchronized to include that cost/latency bound along with the social-link handoff, lazy dual-brain fallback, screenshot capability declaration, and on-device OCR.
- Exact-head CI and phone validation remain required; call takeover remains outside this work scope.


### Architecture documentation refresh propagated to screen-vision stack (2026-12-21)
- The synchronized branch includes the corrected exact-head CI status, the ULTRON one-search/five-result cap, and the paid-online/offline-free usage boundary.
- Current exact-head validation is still pending; phone testing remains outstanding. Call takeover remains outside this development scope.


### Submodule metadata repair propagated to screen-vision stack (2026-12-21)
- The synchronized branch now includes the `.gitmodules` URL mapping for the tracked llama.cpp gitlink, so Actions checkout cleanup can resolve the submodule path.
- Exact-head CI is required to confirm the metadata repair; no merge to main or phone validation is claimed.


### Calendar permission minimisation propagated to screen-vision stack (2026-12-21)
- The synchronized branch includes the reduced Calendar permission request: READ_CALENDAR only for event reading; event creation uses a user-reviewed Android calendar composer and no longer requests WRITE_CALENDAR.
- Exact-head CI and device permission-grant/denial validation remain pending; call takeover remains outside this development scope.
