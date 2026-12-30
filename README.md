<p align="center">
  <img src="logo.jpg" alt="Remind Until Done Logo" width="128" />
</p>

<h1 align="center">Remind Until Done</h1>
<p align="center"><strong>Offline reminders that don't give up.</strong></p>

A completely offline Android app for personal reminders, quick idea capture, and "read later" documents — with no cloud sync, no login, no ads, and **zero `INTERNET` permission**.

---

## Core Features

### 1. Inbox & Reminders
- **Inbox**: Capture instant ideas, random thoughts, and quick notes without a date or alarm. Convert any Inbox item into a scheduled Reminder with one tap.
- **Reminders**: Scheduled tasks with exact alarms and optional repeating schedules (**One-time**, **Daily**, or **Custom days**).

### 2. Smart "Remind Until Done" System
- **Early Completion**: Finish a reminder ahead of time and tap **Done Early** to cancel today's alarm. Repeating tasks automatically schedule the next occurrence (e.g., tomorrow at 7:00 PM).
- **Persistent Retry / Nagging**: If you miss, ignore, or swipe away a reminder notification without marking it Done, the app keeps reminding you automatically (`Off`, `15 min`, `30 min`, `1 hr`, `2 hr`).
- **Retry Guardrails**: Configure **Quiet Hours / Cutoff Time** (e.g., stop retrying overnight `11:00 PM – 7:00 AM`, or resume when quiet hours end) and **Max Retry Count**.
- **Notification Actions**: Every reminder notification includes direct **Mark Done**, **Snooze**, and **Tomorrow** actions.
- **Ongoing / Sticky Toggle**: Optional per-reminder setting to keep the notification pinned until marked Done.
- **Reboot Persistence**: Automatically reschedules all active alarms and pending retries after a device restart.

### 3. Frictionless Quick Capture
- **Fast-Add Button**: Capture notes or reminders in seconds inside the app.
- **Share Sheet Support**: Share text, web links, PDFs, images, or files directly from other apps into **Until Done** as an Inbox note or scheduled Reminder.
- **Quick Settings Tile & Launcher Shortcut**: Open a floating Quick Capture popup from anywhere on your phone.

### 4. Documents & "Read Later" Attachments
- Attach local files (PDFs, images, documents) or save web links to any Inbox item or Reminder.
- Choose to **Save internal copy** (stays intact even if the original file moves) or **Keep local reference**.
- Add a **"Context / Where I left off"** note on every attachment (e.g., page number or why you saved it).

### 5. Organization & Local Backup
- Color-coded tags (`Idea`, `Task`, `Read`, plus custom tags) and fast local search across items and attachments.
- **History / Completed** view to review or restore finished tasks.
- One-tap local **Backup & Restore** exporting a single `.zip` containing JSON data and internal attachments.

---

## Building from Source

Requires JDK 17+, `aapt2`, `d8`, `apksigner`, `python3`, and Android SDK `android-34`:

```bash
./build.sh
```

This runs the unit tests (`LogicTests`) and builds the signed debug APK at:
`build/outputs/apk/debug/remind-until-done-debug.apk`
