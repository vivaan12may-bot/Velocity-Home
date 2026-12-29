# VELOCITY — Project Progress

Last updated: 2026-12-21
Repository: https://github.com/vivaan12may-bot/Velocity-Home
Current branch: `main`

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


### Shared contacts capability enforcement (2026-12-21)
- Static review found that contact lookup was implemented through the existing contact-confirmation activity, but the Jarvis dispatcher did not explicitly check the shared `CONTACTS_READ` capability before launching it.
- Added a profile-policy check before contact lookup. All six registered profiles continue to share the capability; unknown profiles are refused before the contact activity opens.
- The contact activity still requests Android READ_CONTACTS at runtime, resolves names locally, asks the user to choose among ambiguous contacts/numbers, and opens only the native dialler or message composer after confirmation.
- Change commits: `a1ef31539f4f880eca0dca677df2c81a4a22e548` (policy gate) and `0ea722e3dc5048c05b024cf76cd83021ad12d073` (formatting).
- The previous exact-head PR #15 run `50764554788` passed unit tests, APK assembly, temporary-source cleanup and artifact upload for the earlier head. This contact-policy change is newer and still requires a fresh exact-head CI run.
- Phone validation remains outstanding. Gmail OAuth/API integration and broader app-specific browser workflows are not implemented; do not describe them as complete.


### Exact-head CI status and architecture documentation correction (2026-12-21)
- Confirmed PR #15 run `50764554788` and PR #16 run `50764634896` both completed successfully, including Android unit tests, debug APK assembly, llama.cpp temporary-source cleanup, and artifact upload.
- Corrected the dual-brain architecture document, which still referenced older in-progress run IDs and did not distinguish the later contact-policy change from the passing CI heads.
- Newer parent head `1f364d14f09f83c82205e61dab1183bd7bc2adf2` includes the contact-policy guard and updated progress record. Its fresh Android CI run `50780182811` is in progress; no pass is claimed yet.
- The screen-vision branch has been synchronized onto the latest parent tree with merge commit `84330afb337830e5bb312fcb2e138ed4797cdcd0`; it is two commits ahead and zero behind the parent. Its fresh exact-head CI is still to be confirmed.
- Phone testing, live provider checks, model benchmarks, and the explicitly excluded call-takeover work remain separate from this CI result.

### Latest exact-head CI confirmation (2026-12-21)
- PR #15 latest head `e0cc3e06bd9daf2aea2fcc3c0ae4fec82ae0f621`: Android workflow run `50780328270` completed successfully.
- PR #16 latest head `2425c5d5fe7b01ba3416527f17166d1f6f20eb87`: Android workflow run `50780417398` completed successfully.
- Both exact-head runs passed legacy gateway regression tests, Android unit tests, debug APK assembly, pinned llama.cpp source restore, temporary-source cleanup, and APK artifact upload.
- PR #16 is based on the latest PR #15 head and compares as four commits ahead, zero behind. Both PRs remain open and unmerged.
- CI success confirms build/test pipeline only; it does not replace real-device validation, provider/account configuration, offline model installation, or cross-app testing.
- Remaining non-phone work includes completing static review of the PR diffs and resolving any concrete code/configuration gaps. Phone-only validation has not yet been reached.
- Call takeover remains explicitly out of scope and untouched.

### Screen-vision branch sync and CI refresh (2026-12-21)
- After recording the successful exact-head CI results, merged the updated PR #15 branch into PR #16's history without changing its screen-vision implementation.
- Screen-vision branch sync commit: `ccbb3f805ccb76f7f9efbdf07a822f24a12b12fe`. The sync carries the current `Progress.md` entry and has both the prior screen-vision head and latest shared-device-control head as parents.
- PR #16's previous exact-head CI run `50780417398` passed at `2425c5d5fe7b01ba3416527f17166d1f6f20eb87`; the new sync head requires a fresh exact-head run.
- PR #15 exact-head CI remains green at `e0cc3e06bd9daf2aea2fcc3c0ae4fec82ae0f621` (run `50780328270`).
- PRs remain open and unmerged. Static review and remaining non-phone integration work continue; phone-only validation has not yet been reached.

### Apply sensitive-screen policy to direct accessibility actions (2026-12-21)
- Static review found that the sensitive-screen guard was applied in the model-planned app-task loop, but direct `tap` and `type` actions could reach the same accessibility helpers without checking the surrounding screen.
- Updated `WatcherService` so every visible-label tap, including direct taps and tap-then-type, checks the current bounded on-device accessibility text with `AppTaskSafety`. A benign label such as Continue/Next is now refused when the visible context indicates authentication, credentials, payment, or another guarded flow.
- Direct typing now applies the same sensitive-screen check before writing into the focused editable field.
- Existing `AppTaskSafetyTest` already covers benign labels on sensitive screens and blocks typing on credential/payment screens; the runtime enforcement now uses that policy consistently.
- Change commit: `43fc7a93f89a6604ce22e07570cda20b96789dda`.
- Fresh exact-head Android CI is required. No phone behaviour is claimed until tested on-device.

### Enforce capability policy before direct screen access and app launch (2026-12-21)
- Static review found that direct screen reads and direct accessibility actions relied on the accessibility service being enabled but did not consistently check the active profile's shared capability contract. App-task capability checks occurred after the target app had already been launched.
- Updated `WatcherService` to check `SCREEN_READ` before returning visible screen text, and both `SCREEN_READ` and `APP_INTERACTION` before dispatching direct UI actions or launching an app task.
- The explicit stop/cancel action remains available so a task can always be stopped even if a profile is not authorised.
- Change commit: `f0028fe115f619def37fa35dd50ec10bf3b300a1`.
- Fresh exact-head Android CI is required. This is a static enforcement improvement; no phone behaviour is claimed until on-device testing.


### Calendar read failure and ongoing-event handling (2026-12-21)
- Static review found that the Calendar provider adapter converted provider/query failures into an empty event list, which could incorrectly tell the user that no events exist.
- Changed the adapter to distinguish an unavailable/failed read (null) from a successful read with zero events (empty list); the voice response now gives a permission/provider recovery message for the former.
- Changed the time filter to include events whose end time is still in the future, so an event already in progress is not omitted.
- This does not yet expand recurring-event instances; Android provider recurrence behaviour and device data still require phone validation.
- Parent branch commit records this change; the screen-vision branch must carry the same source and progress update before its next CI run.


### Enforce navigation capability on app launches and global navigation (2026-12-21)
- Static review found that direct `OpenApp`, Back, Home and Scroll actions did not pass through the shared `APP_NAVIGATION` capability gate, even though app-task launches and direct screen interactions were gated.
- Added the shared profile check before launching a named installed app and before accessibility-service global navigation/scroll actions. Unknown profile IDs now fail closed on these paths too.
- Stop/cancel remains exempt from interaction permissions so a running task can always be stopped.
- This is a policy consistency fix; Android permission and app-level boundaries still apply. Exact-head CI and phone validation are required.


### Honour requested calendar date ranges (2026-12-21)
- Static review found that calendar phrases mentioning today, tomorrow or this week were parsed as a generic upcoming-events request, so the spoken range was ignored.
- `ReadCalendar` now carries an explicit range; the provider query filters events by overlap with the requested local-day/week window, while generic calendar requests retain the upcoming-events behaviour.
- Added parser tests for today, tomorrow, this week and generic upcoming requests.
- Recurring-event expansion and actual provider behaviour still require phone validation; this change does not claim that recurring instances are fully surfaced.


### Calendar query Kotlin inference correction (2026-12-21)
- Exact-head CI exposed a Kotlin type-inference error in the nullable Calendar provider query implementation introduced during the read-failure/range correction.
- Rewrote the full `DeviceCalendar.kt` adapter to use an explicitly typed nullable cursor and a concrete `ArrayList<DeviceCalendarEvent>` result inside `Cursor.use`, preserving provider-failure versus empty-result distinction, ongoing-event inclusion and date-range overlap filtering.
- The failed runs `50786240681` (PR #15) and `50786365720` (PR #16) both failed at `:app:compileDebugKotlin` on this same adapter inference error; no unrelated failure was reported in their logs.
- Fresh exact-head CI is required for both branches after this fix.


### Remove unused direct calendar-write surface (2026-12-21)
- Confirmed user-facing event creation uses Android's reviewable `ACTION_INSERT` calendar composer; VELOCITY does not insert events directly into the Calendar provider.
- Removed the unused direct-write adapter/result types and the unnecessary `WRITE_CALENDAR` manifest permission. Calendar reading still uses `READ_CALENDAR`; event drafts remain user-reviewed and user-saved in the calendar app.
- This reduces unused privileged surface and aligns the manifest with the actual implementation. Exact-head CI is required.


### OCR fallback safety parity review (2026-12-21)
- Static review found that screenshot-derived OCR taps used only the OCR-specific text guard, while ordinary accessibility taps also used the broader shared `AppTaskSafety` policy.
- Updated `OcrTapSafety` to apply both guards. OCR fallback now also refuses shared-policy cases such as sign-out labels and billing/security-settings screens, while retaining OCR-specific credential checks such as PIN.
- Added unit tests for sign-out labels, billing screens and security-settings screens.
- Code commits: `2b88e932f8b529219c49407d6dc9e0fbd1b7a28a` (shared safety enforcement) and `621ddfe35b31c5e3506f4fb6b638c080053a461d` (regression tests).
- Previous exact-head Android CI for PR #16 passed on head `7fa2a38cdea8d1915d90bed85e9f608843bd814b` (run `50783796037`). The two new commits require fresh exact-head CI; no pass is claimed for them yet.
- Phone testing remains outstanding. This change does not expand the set of actions the planner may perform.


### Close superseded YouTube search PR (2026-12-21)
- Reviewed the remaining open PR #8. Its only change was the YouTube search-field resolver and focus/type/submit flow, and the same implementation is already present in `main`.
- Closed PR #8 as superseded (not merged) and left an explanatory audit comment; no source change was needed.
- The active phone-control stack remains PR #15 plus PR #16. Phone validation is still outstanding.


### Refresh pull-request verification records (2026-12-21)
- Updated PR #15's description to record the exact-head successful Android run `50783620574` and clarify the remaining real-device scope.
- Updated PR #16's description to include the OCR safety-parity fix, current branch commit `09ecb2f7077f3fdb26f16906a570dc5a3fb8e2a3`, and in-progress exact-code CI run `50789153761`.
- No review submissions or unresolved inline review threads were found on PRs #15 or #16.
- PR #15 and PR #16 remain open and unmerged; do not merge until non-phone review/CI is complete and the remaining gate is phone testing.


### Correct exact-head CI references (2026-12-21)
- Rechecked the live PR metadata: PR #15 head is `2fb9459b191ded0a13784cc8cd21560cf3f0de54`, not the older `79c6034` recorded in its previous description.
- Confirmed exact-head run `50787225936` for PR #15 completed successfully, including Android unit tests, APK assembly, cleanup and artifact upload.
- Refreshed PR #15's validation record to cite that exact-head run.
- PR #16's latest branch commit is `b80a428b8fc7ef8a0cb7db478e666bed5e4dcf1d`; the latest code/test commit is covered by run `50789153761`, which is still running through unit tests and APK build.
- Refreshed PR #16's validation record without claiming a pass before the workflow completes.


### Clarify PR #16 validation commit (2026-12-21)
- Updated PR #16's validation section to identify the exact source/test commit covered by run `50789153761` and distinguish later progress-only commits.
- This avoids describing a documentation-only branch update as if it had changed the Android source under test.
- Run `50789153761` was still in the Android unit-test/debug-APK step at the last check.


### Merge compound app-message routing (2026-12-21)
- Merged PR #14 into `main` after exact-head Android CI run `50789574705` passed all steps, including unit tests, debug APK build, cleanup and artifact upload.
- Merge commit: `0a6b0acafd9dd6b4288461c3e680f6b507024031`.
- The parser preserves app, recipient and dictated message in a draft-only app task; it does not send or publish the message.
- Instagram navigation and draft behaviour remain part of real-phone validation.


### Rebase conflict resolution for shared device-control PR (2026-12-21)
- PR #14 was merged to `main`, after which GitHub reported a merge conflict on PR #15 because both branches had appended to `Progress.md`.
- Created `feature/shared-device-control-main-sync` directly from the updated `main` and ported the exact 20 changed files from the tested PR #15 branch. This preserves the merged PR #14 source and progress entry while applying the shared device-control changes on top of current main.
- Verified the new branch is strictly ahead of `main` by 20 commits and is not behind it; no divergent main commits remain.
- The ported Android source is byte-for-byte from the previously tested PR #15 head; a fresh CI run on the replacement PR is still required before merging.


### Replacement shared device-control PR opened (2026-12-21)
- Opened PR #17 from `feature/shared-device-control-main-sync` to `main` because PR #15 became non-mergeable after PR #14's merge-log update touched the same progress file.
- PR #17 is based directly on current `main`; GitHub reports it mergeable and the branch is not behind.
- New exact-head Android workflow run `50791443871` is queued for PR #17 head `bc2338394dfe51e88dd0aed552f8863e92dd99b3`.
- The original PR #15 remains open temporarily as a fallback until the replacement PR's exact-head CI completes.


### Rebase screen-vision work onto conflict-free shared-device branch (2026-12-21)
- Created `feature/universal-screen-vision-main-sync` from `feature/shared-device-control-main-sync` and ported the exact nine screen-vision/OCR files from the previously CI-tested PR #16 branch.
- Preserved the OCR safety-parity change and its regression tests. Parent shared device-control code is inherited from the new parent branch; no call-takeover or wake-word model work was included.
- A new PR and fresh exact-head Android CI are required before merge.


### Replacement screen-vision PR opened (2026-12-21)
- Opened PR #18 from `feature/universal-screen-vision-main-sync` to `main`, stacked on the conflict-free shared device-control branch from PR #17.
- PR #18 includes the shared device-control changes plus the nine screen-vision/OCR files ported from the previously tested PR #16 branch.
- Fresh exact-head Android CI run `50791643076` was started for PR #18 head `fa1940d5cf84fb01e7216e57f27582fd30049405`; the run is still in progress. This progress-only update will require CI on the latest branch head as well.
- Old PRs #15 and #16 are retained temporarily until the replacement PRs pass CI; they are not merge targets.


### Supersede conflicting original PRs (2026-12-21)
- Closed original PR #15 as superseded by replacement PR #17 after porting its 20 changed files onto a branch based directly on updated `main`.
- Closed original PR #16 as superseded by replacement PR #18 after porting its screen-vision/OCR changes and tests onto the synchronized shared-device branch.
- Left both replacement PRs open and unmerged pending their fresh exact-head Android CI runs. No source changes were discarded.


### Merge shared device control and screen vision (2026-12-21)
- Merged PR #17 (shared device capabilities for JARVIS, ULTRON, FRIDAY, EDITH, AVA and VISION) into `main` after exact-head Android CI run `50791493013` passed. Merge commit: `aafada66b8bcfcf9dcecec6187b977657694b8ba`.
- Merged PR #18 (on-device screen OCR and guarded OCR-label fallback) into `main` after exact-head Android CI run `50791865983` passed. Merge commit: `a27385f63210adc590fa090bb91bb85b2df8c76e`.
- Both PRs were mergeable at merge time and had no submitted reviews or inline review threads. PR #14 was already merged previously.
- The two feature PRs are now merged. A final combined `main` workflow run must still be checked before marking the automated merge/build milestone complete.
- Remaining validation is on a real Android phone: runtime permission flows, accessibility behaviour across apps, OCR/screenshot behaviour, online/offline provider and model paths, and the combined end-to-end test. No phone testing is claimed.
- Wake-word model work and call takeover remain intentionally out of scope and untouched.
### Direct phone actions and richer screen gestures (2026-12-29)
- Added explicit `CALL_PHONE` and `SEND_SMS` Android permissions. Named-contact and direct-number call/message commands now route through the same on-device recipient resolution flow.
- Explicit calls use Android `ACTION_CALL` after the user has issued a call command and Android grants Phone permission; ambiguous contacts and multiple numbers still require the user to choose.
- Explicit SMS commands preserve the dictated text and show the exact recipient and message for user confirmation before using Android's SMS service. Missing or invalid recipients/messages fail closed.
- Incoming cellular-call broadcasts now attempt to match the supplied incoming number against local contacts and announce the saved name once per ringing call using Android text-to-speech. Android 10+ and some OEM/carrier builds may redact the incoming-number extra; those calls are announced as private/unavailable rather than guessed.
- Extended app-task planning/execution with directional left/right/up/down swipes and a bounded long-press on one uniquely labelled, visible accessibility target.
- These changes are code-level implementation only. Android runtime permission flows, carrier caller-ID availability, OEM behaviour, SMS delivery, and gestures have not yet been verified on a physical phone.
- The app-task planner still relies on accessibility labels plus OCR text. It does not yet have visual chessboard-state recognition or reliable piece-coordinate/drag planning for arbitrary custom-rendered games; do not claim that it can independently play Chess against a named bot until that capability is implemented and tested.
- Next: add focused parser/gesture tests, run Android unit tests and debug APK CI against this exact branch head, fix all failures, then complete the missing game-board visual understanding before considering a merge to `main`.
### Accessibility-labelled drag support (2026-12-29)
- Added a model-planned `drag` step that moves from one uniquely labelled visible accessibility target to another using Android's AccessibilityService gesture API.
- This can support board/item movement only when the target app exposes both source and destination as distinct accessibility labels. It is not yet chessboard recognition: custom-rendered boards with no labelled squares still need a visual board detector and piece-position model.
- Updated the PR scope to distinguish available swipe/long-press/labelled-drag primitives from the still-missing game-specific visual reasoning.
- The phone-action Activity now also requests `READ_PHONE_STATE` from an Activity context when needed for incoming-call state/caller announcements; declining it does not block the explicitly requested call/message flow.
- Added shared `PHONE_CALL`, `SMS_SEND`, and `CALL_STATE_READ` capability identifiers to the six-profile device contract, and gated contact/number call and SMS command dispatch through the active profile's shared policy.
- Incoming-caller TTS now holds the phone-state broadcast with `goAsync()` until speech completes or fails, so the short announcement is less likely to be cut off when the receiver process returns.
- Changed the contact-action Activity to a transparent window and hid its routine resolving text, so a uniquely resolved direct call no longer flashes an intermediate grey page. Android permission prompts and ambiguity dialogs remain visible when required.
- Added a Chess.com/Fhork app-task example to the intent planner. The task planner is instructed to use exact visible bot labels and only move pieces when the board exposes uniquely labelled source/destination controls; it must ask rather than guess when board state or legal moves are not readable.
- Explicit full-game requests now receive a larger but still bounded app-task action budget (up to 128 verified steps, with the existing retry cap and stop command). The planner is told not to stop just because the match has launched; it must continue move-by-move only when the board state and labelled controls are readable.
- Added a guarded OCR fallback for drag gestures: if accessibility exposes no labelled source/destination nodes, VELOCITY can resolve two exact, unique visible text labels from the same fresh screenshot and drag between their detected bounds. The fallback rejects ambiguous labels, off-screen bounds, and sensitive-screen contexts. This improves support for custom-rendered boards, but does not itself recognise chess pieces or determine legal chess moves.
### General game control coverage (2026-12-29)
- Generalized the on-device app-task planner from chess-specific wording to all game genres, including racing, sports, platform, action, puzzle, and board games.
- The planner now reasons in terms of visible menus, HUD/control evidence, taps, directional swipes, long-presses, and drags. It explicitly treats steering, acceleration, braking, boost, and jump as separate controls when they are exposed on screen.
- Expanded the bounded multi-step task budget to all game-like goals (up to 128 verified steps with the existing retry cap), rather than only chess-specific phrases.
- Rocket League Sideswipe is included as a target example: sustained steering touch/drag and separate boost/jump controls require current screen evidence. Generic multi-touch joystick execution and reliable visual understanding of unlabeled game controls are still incomplete; do not claim arbitrary-game autonomy yet.
- The current implementation can automate labelled/OCR-detectable controls and generic swipes/drags. A dedicated visual game-state/control detector and simultaneous multi-touch joystick support remain necessary for games whose controls are icon-only or continuously held.

### Remove unnecessary phone-state permission from direct call/message flow (2026-12-29)
- Static review found that `ContactActionActivity` requested `READ_PHONE_STATE` before resolving a contact or executing a direct-number action, even though that permission is not required to place the user's explicitly requested call or prepare the SMS confirmation.
- Removed that unrelated permission request from the direct call/message path. Contact lookup still requires `READ_CONTACTS`; direct calling still requires Android `CALL_PHONE`; SMS still requires `SEND_SMS` and an explicit recipient/message confirmation.
- Incoming caller announcement remains a separate receiver capability and may still be limited by Android/OEM/carrier caller-ID restrictions and permission availability.
- This reduces an unnecessary permission interruption; it does not prove successful calls or SMS delivery on a phone. Exact-head Android CI and physical-device validation remain outstanding.


### Direct-call flow cleanup (2026-12-29)
- Removed the now-unused `READ_PHONE_STATE` permission-request callback and dead continuation state from `ContactActionActivity`. The direct call/message Activity no longer contains a path that can unexpectedly prompt for call-state access.
- Direct contact calls still resolve the requested contact locally, ask the user to choose if multiple people/numbers match, request Android `CALL_PHONE` only when needed, and then use `ACTION_CALL` for the explicitly requested call.
- Direct-number calls skip contact lookup and require a valid number plus Android `CALL_PHONE` permission.
- SMS remains separate: exact recipient/message confirmation is required before sending. Caller announcement remains in `CallStateReceiver`, not this Activity.
- This is a static code cleanup, not a successful-call claim. CI and physical-device validation are still required.


### Incoming caller announcement wording (2026-12-29)
- Updated `CallStateReceiver` to speak the requested phrase: **“Sir, you have a call from [caller].”**
- For a saved contact, the placeholder is the locally resolved contact display name. For a number not found in contacts, it says “an unknown number”; when Android redacts the number, it says “a private or unavailable number” rather than guessing.
- Keeps the existing once-per-ringing-call announcement guard and TTS completion/error cleanup.
- This changes the announcement wording and retains the existing Android caller-ID limitations. It has not yet been verified on a physical phone; exact-head Android CI is pending.


### Caller identification fix — Android CallScreeningService (2026-12-29)
- Replaced caller-name extraction from the deprecated PHONE_STATE broadcast extra with Android's supported CallScreeningService caller-identification API, which reads the incoming telephone handle from Call.Details.
- Added an explicit VELOCITY Settings control to request Android's ROLE_CALL_SCREENING after the user taps it. Android still requires the user to approve the role; it is not silently granted.
- The screening service immediately allows incoming calls and does not block, reject, or silence them. It then resolves the number against local contacts and announces the saved display name, or “an unknown number” if no contact matches.
- The phone-state receiver now records call state only and clears the announcement de-duplication marker when the call ends. It no longer announces a misleading private number from the deprecated broadcast path.
- Restricted/private presentation, unsupported call types, OEM/carrier restrictions, missing role approval, or missing contacts permission can still prevent a name from being available.
- Code update only: exact-head Android CI and physical-device behaviour remain unverified. Enable Caller identification in VELOCITY Settings before testing.


### Bounded simultaneous-touch support (2026-12-29)
- Added a model-planned multi_touch step for two distinct controls that are both exposed with unique, exact accessibility labels on the current screen.
- VELOCITY derives both touch locations from the live accessibility tree and dispatches two simultaneous Android gesture strokes. The press duration is validated to 100–600 ms; model-generated coordinates are never accepted.
- The controller re-observes the app after the gesture and continues only through the existing bounded observe/plan/act loop. Ambiguous, missing, off-screen, duplicate, or safety-blocked controls cause a retry and eventual safe stop.
- This enables bounded simultaneous button presses where games expose labelled controls. It does not yet provide persistent joystick holds, icon-only control recognition, arbitrary visual game-state understanding, or unrestricted control of every Android function.
- No physical-device test is claimed. Exact-head Android CI is required before this change can be considered validated.


### Bounded press-and-hold control (2026-12-29)
- Added a model-planned hold action for one exact, uniquely labelled, enabled and visible accessibility control.
- The service derives the touch point from the current accessibility node bounds and dispatches a bounded Android press-and-hold for 100–3,000 ms. It rejects ambiguous, missing, off-screen, or safety-blocked targets and re-observes the app afterward.
- This supplies a reusable short hold primitive for labelled controls. It is not an indefinite joystick latch, free-position joystick control, or arbitrary icon recognition; those require additional visual/gesture work.
- No physical-device validation is claimed. Android CI must pass against the latest PR head.

### All-genre game-planner coverage (2026-12-29)
- Expanded the on-device game planner's genre guidance to explicitly cover racing/driving, sports, platformers, action/adventure, RPG/MMORPG, strategy/RTS, tower defence, puzzle/match, board/card, simulation/sandbox, rhythm/music, fighting, and survival/crafting games.
- Added genre-aware examples for likely control categories (such as movement, pass/shoot, jump, inventory, dialogue, selectable units, tiles/cards, building, and timed prompts), while requiring every action to be grounded in controls actually visible and unambiguous on the current screen.
- This is broad planner coverage, not a claim of perfect autonomous play in every title. Games with icon-only controls, continuous analog inputs, inaccessible state, or complex visual boards still need stronger visual recognition and/or game-specific adapters. Existing bounded gesture limits and safe-stop behaviour remain in force.
- Android CI must pass on the new exact branch head; physical-device testing has not been performed.

### OCR-first observation for custom-rendered games (2026-12-29)
- Fixed an observation gate in the app-task loop: it previously stopped/retried immediately when the AccessibilityNode tree contained no readable text, before screenshot OCR could run.
- VELOCITY now attempts the existing on-device screenshot OCR even when accessibility text is empty, then plans from the combined accessibility/OCR snapshot. If both sources are empty, it retries without taking an action.
- Updated the safety checks for tap/type/hold/multi-touch/drag planning to use the same combined observation where applicable, so OCR-derived context is not discarded before action checks.
- This improves entry into custom-rendered games and screens with sparse accessibility semantics, but OCR still recognises text only; it does not detect arbitrary icons, game pieces, joystick locations, or continuous game state.
- Exact-head Android CI is required. No physical-device testing is claimed.

### Genre-aware long-session budgeting (2026-12-29)
- Expanded the app-task session classifier so puzzle solving, chess/board/card turns, strategy/defence, rhythm, platforming, sports actions, quests/bosses, crafting and survival goals receive the larger bounded game-session budget.
- This avoids treating many non-racing genres as short ordinary app tasks that stop after 16 actions. The existing maximum of 128 observed steps and retry/safe-stop cap remains unchanged.
- The classifier is still a heuristic; a larger budget does not imply the planner can read every game's state or safely perform every action. Exact-head Android CI and physical-device validation remain required.


### On-device VISION screen descriptions (2026-12-29)
- Added a bounded screenshot-to-JPEG path in ScreenVision; it captures the current display through Android's AccessibilityService screenshot API, copies the hardware-backed image safely, and rejects empty or oversized image payloads.
- When the active VELOCITY profile is VISION, the app-task observer can pass that screenshot to the dedicated local multimodal model and append its text description to the accessibility/OCR snapshot.
- Other AI profiles do not invoke image inference or trigger a VISION model switch. VISION inference uses the existing serialised LocalBrain model manager and remains on-device; no screenshot upload was added.
- The visual prompt requests descriptions in words and explicitly forbids invented coordinates or hidden state. Existing action validators still require visible labels/unique targets for taps and gestures, so a visual description alone cannot authorise a guessed touch.
- This is an initial visual-context bridge, not full game-state recognition or universal game control. VISION model/projector installation, device performance, screenshot permission/API behaviour, and real-game recognition still need CI and physical-device validation.


### VISION evidence handling in the game planner (2026-12-29)
- Updated the app-navigation planner instructions to recognise accessibility text, on-device OCR, and optional VISION descriptions as distinct current-screen evidence sources.
- VISION descriptions may help interpret scene/game state, but are explicitly treated as fallible context. The planner is forbidden from turning visual guesses into control labels or coordinates; Android still has to resolve a unique live accessibility/OCR target before labelled actions execute.
- This closes a prompt mismatch where the observer supplied a VISION description but the planner was told to rely only on accessibility text. It does not make icon-only controls actionable without a separately verified target.


## Chat model identity in the brain status line (2026-12-29)
- Replaced the idle `BRAIN: WAITING` label with the selected AI's configured offline model filename when the chat opens.
- Switching AI profiles updates the label to that profile's registered model filename.
- After an inference request, the existing runtime status continues to replace this idle label with the actual online provider model ID or offline model path used, or an unavailable state.
- This is a UI/status change only; it does not change model routing or install models.
- Android CI and physical-device behaviour remain to be verified on this branch.


## User-calibrated game controls (2026-12-29)
- Added a per-game control map storing normalised screen points selected by the user; no language-model-generated touch coordinates are accepted.
- Added a screenshot-based calibration activity. The accessibility service captures the currently visible game (or launches Rocket League Sideswipe when calibration is requested from VELOCITY chat), then the user selects and taps positions for joystick centre, four movement directions, jump and boost.
- Added a bounded game-control action for the planner. Movement gestures are derived only from the saved joystick centre and saved directional point; jump/boost gestures use saved button points. Durations are limited to 100–1800 ms.
- Control maps are scoped to the exact game package and shared across all six AI profiles. A profile can use only controls actually calibrated for that app.
- Existing observe/plan/act/verify loop remains responsible for deciding when to use a calibrated control. No claim of RL Sideswipe match completion or winning is made; calibration, timing, simultaneous joystick/button combinations, gameplay quality and device compatibility still require real-phone testing.
- CI and physical-device verification are pending for this change.


## Simultaneous calibrated game inputs (2026-12-29)
- Added a planner action that combines one calibrated joystick direction with one calibrated jump or boost button in a single Android multi-stroke gesture.
- Both touch paths come exclusively from the per-game points the user saved in the calibration screen; the planner supplies only allow-listed control names and a bounded duration.
- This provides a basic control primitive needed by games such as Rocket League Sideswipe, but it is not yet a game-specific strategy or guarantee of competitive play. Gesture timing, simultaneous input acceptance and control response must be validated on the phone.


## Calibration capture timing (2026-12-29)
- When calibration launches Rocket League Sideswipe from chat, VELOCITY now allows approximately 20 seconds after the game window appears so the user can enter a practice match before the calibration screenshot is taken.
- When calibration is requested while the game is already foreground, the capture uses a short settle delay instead.
- This avoids calibrating against the title/menu screen when the actual joystick and gameplay buttons are not visible.


## Monoposto racing-control support (2026-12-29)
- Extended the per-game calibration map with accelerate, brake, gear-up and gear-down touch points in addition to steering directions.
- Added those controls to the screenshot calibration UI and allow-listed game planner/executor. Each press uses only the exact point the user saved for that installed game package and a bounded duration.
- This covers the basic touch-control primitives needed by Monoposto when its current control layout is calibrated. It does not yet infer racing telemetry, optimal braking points, racing lines, gear strategy or reliably drive a race to completion.
- Hunter Assassin needs a different control path: frame-by-frame recognition of the player, enemies and safe reachable destinations, followed by verified destination taps. Static joystick/pedal calibration alone is not an adequate implementation for that game, so it is not being represented as supported yet.
- No physical-phone testing has been performed; latest CI must pass before merge.


## Full game settings and performance audit planning (2026-12-29)
- Extended the shared app-task planner with a systematic read-only audit mode for explicit game requests to inspect, optimise or check everything.
- The audit is instructed to inspect every accessible in-game settings category and submenu, including controls/layout, steering and movement sensitivity, camera settings, graphics, frame-rate, display, audio, gameplay assists, difficulty, accessibility and any additional categories actually present.
- It must record visible setting names/current values, continue through categories, and explicitly report settings that are unavailable, locked or unreadable rather than guessing.
- The audit does not change settings. It produces findings and proposed changes with reasons, then waits for the user's approval before applying anything. Purchases, accounts, privacy/security, permissions, credentials and unrelated personal data are out of scope.
- Performance recommendations must distinguish graphics quality from frame-rate, consider device capability and thermal/battery trade-offs, and cannot claim improvements without measurements. Android protected/developer settings are not modified.
- This is planner-level support using the existing accessibility/OCR observation loop, not proof that every game exposes all settings or that all settings can be read. No physical-device validation has occurred.
