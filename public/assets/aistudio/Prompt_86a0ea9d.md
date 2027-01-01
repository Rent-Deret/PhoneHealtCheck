VIBE CODING PROMPT — FLOATING WARNING & CONTEXTUAL INFORMATION SYSTEM

1. Main Objective

Redesign the existing warning and informational notification system across the entire application.

Replace permanently displayed warning banners, inline information boxes, and explanatory warning panels with a unified Floating Warning Popup System.

The goal is to create a cleaner, more compact interface while preserving all important warnings, technical explanations, permission notices, and system limitation information.

Core Behavior

Instead of displaying large warning boxes directly inside application pages:

1. Remove unnecessary permanently visible warning banners.
2. Replace each warning banner with a small, clearly recognizable information or warning icon.
3. When the user clicks the icon, display its corresponding warning in a floating popup.
4. When the popup is dismissed, return to the previous interface without changing the current page state.

The warning content must remain accessible at all times through its associated icon.

---

2. Replace Existing Warning Banners

Apply this transformation to all warning and informational components, including the following areas:

A. Hardware Test

Replace the permanent permission information banner:

"Permissions (Camera, Microphone) are requested strictly when you start those specific tests. PhoneCareCheck does not record or save audio/video."

With a compact information icon.

When clicked, display a floating popup containing the complete original permission explanation.

Do not remove permission requests or change the actual camera and microphone testing functionality.

B. Battery Care — Calibration

Replace the permanent warning:

"Software cannot physically recalibrate lithium-ion cell hardware. These checks evaluate software-level reporting accuracy and voltage consistency safely."

With a clickable information icon.

On click, show a floating explanation containing the original warning text.

Preserve all existing battery calibration and diagnostic functionality.

C. Battery Care — Kernel & Hardware Access

Replace the inline warning:

"Entry-level kernels frequently omit battery current and charge counter hardware registers."

With a floating warning popup triggered by its information icon.

Preserve the existing kernel and hardware access diagnostic information.

Do not imply that clicking the warning icon grants additional kernel permissions or hardware access.

D. Device Monitor

Replace the permanent warning:

"Sampling modes adjust monitoring refresh frequency only and never modify CPU, GPU, memory, or kernel settings. Unavailable metrics reflect non-root Android restrictions."

With a compact information icon.

On click, display the full explanation in a floating popup.

Keep all existing monitoring modes:

- Low Impact.
- Balanced.
- Real-Time.

Do not change their sampling behavior.

E. Repair Assistant

Replace the permanent warning:

"Driver or kernel modifications require manufacturer-authorized system privileges. PhoneCareCheck provides read-only detection and safe settings shortcuts."

With a compact warning icon.

On click, display the complete warning explanation.

Preserve all existing repair detection, recommendations, and settings shortcuts.

Do not introduce root-dependent operations.

---

3. Floating Popup Design

Create a reusable component named:

"FloatingWarningPopup"

The component must support multiple warning categories:

- Information.
- Warning.
- Restriction.
- Permission.
- Hardware Limitation.
- Safety Notice.

Popup Appearance

Use a modern floating card design consistent with the existing dark theme.

Visual requirements:

- Rounded corners.
- Subtle shadow or elevation.
- Semi-transparent background overlay when appropriate.
- Clear title.
- Warning or information icon.
- Readable message text.
- Close button.
- Smooth opening and closing animation.
- Responsive positioning.
- Proper spacing and typography.

The popup should appear above the current interface without navigating to another page.

Popup Interaction

When the user clicks an information or warning icon:

1. Open the corresponding floating popup.
2. Display the full associated warning.
3. Keep the underlying page visible.
4. Allow the user to dismiss the popup using the close button.
5. Allow dismissal by tapping outside the popup, where appropriate.
6. Support Android Back button dismissal.
7. Prevent accidental activation of underlying controls while a modal popup is open.

Do not automatically display these popups whenever a page is opened.

Only show them when the user explicitly clicks the associated icon, except for genuinely critical system safety dialogs that require separate handling.

---

4. Contextual Warning Icons

Every replaced warning banner must retain a corresponding clickable icon in a logical location.

Examples:

- Hardware Test: Place the information icon near the permission explanation or section title.
- Battery Calibration: Place the icon beside the calibration information heading.
- Kernel & Hardware Access: Place the icon beside the section title.
- Device Monitor: Place the icon near the monitoring mode description.
- Repair Assistant: Place the warning icon beside the driver and kernel access information.

Use consistent iconography:

- Information icon for general explanations.
- Warning triangle for hardware or system restrictions.
- Shield icon for security and permission information.

Icons must be visually distinguishable from decorative icons.

Provide appropriate touch targets for mobile devices.

---

5. Reusable Warning Data Architecture

Do not create separate, duplicated popup implementations for every page.

Implement a centralized warning configuration system.

Each warning should have:

- Unique warning ID.
- Warning category.
- Popup title.
- Full warning message.
- Associated page or section.
- Icon type.
- Optional additional explanation.

Use a reusable component or centralized warning registry.

Example conceptual structure:

data class WarningInfo(
    val id: String,
    val category: WarningCategory,
    val title: String,
    val message: String
)

The popup must retrieve the correct warning content based on the clicked icon.

Ensure that different icons display their own corresponding messages rather than sharing an incorrect generic warning.

---

6. Floating Positioning & Responsiveness

The popup must work correctly across different Android screen sizes.

Requirements:

- Avoid covering the entire screen unnecessarily.
- Keep popup content within screen boundaries.
- Support long warning messages through internal scrolling.
- Avoid clipping text.
- Avoid overlapping the bottom navigation bar or system status bar.
- Support portrait and landscape orientations.
- Maintain correct positioning when the keyboard is visible.
- Adapt popup width to available screen space.

Prefer a centered floating card or a contextual anchored popup, depending on the warning's content and available space.

For longer explanations, use a centered modal-style floating card.

For short explanations, use a compact anchored popup near the clicked icon.

---

7. Animation & User Experience

Implement subtle transitions:

- Fade-in when opening.
- Slight scale-up when appearing.
- Fade-out when closing.

Animations must remain lightweight.

Avoid excessive blur effects, expensive rendering, or continuous animations.

The popup must not interfere with CPU, GPU, or memory monitoring.

Respect Android accessibility settings, including reduced animation preferences where applicable.

---

8. Accessibility

Ensure that the warning system is accessible.

Requirements:

- Information icons must have meaningful accessibility labels.
- Warning messages must be readable by screen readers.
- Provide adequate touch target sizes.
- Maintain sufficient text contrast.
- Support keyboard and Android accessibility navigation.
- Provide an obvious close action.
- Do not communicate warning severity through color alone.

---

9. Important Functional Restrictions

This modification is strictly a UI and interaction improvement.

DO NOT:

- Delete warning messages.
- Change diagnostic calculations.
- Change battery monitoring logic.
- Change CPU/GPU monitoring logic.
- Change permission behavior.
- Modify kernel settings.
- Modify hardware settings.
- Disable safety checks.
- Remove important security explanations.
- Introduce unnecessary permissions.
- Display popups automatically on every page load.

All original warning content must be preserved and accessible through the corresponding floating icon.

---

10. Implementation & Validation

Before implementation:

1. Audit all existing warning banners and informational panels.
2. Identify their original text and associated functionality.
3. Locate the existing UI components.
4. Identify duplicated warning implementations.
5. Design a reusable floating popup component.

After implementation:

- Verify all warning icons are clickable.
- Verify each icon opens the correct message.
- Verify popup dismissal works.
- Verify Android Back button behavior.
- Verify long messages are scrollable.
- Verify popup positioning on different screen sizes.
- Verify dark mode compatibility.
- Verify accessibility labels.
- Verify no existing functionality is broken.
- Build the application and resolve compilation errors.

FINAL ACCEPTANCE CRITERIA

- [ ] Permanent warning banners are removed from the specified sections.
- [ ] Each warning has a corresponding clickable icon.
- [ ] Clicking an icon opens a floating popup.
- [ ] Original warning messages remain intact.
- [ ] Different warning icons display the correct contextual information.
- [ ] Popups can be dismissed without navigating away.
- [ ] Long warning messages remain readable.
- [ ] Popup positioning is responsive.
- [ ] No unnecessary popups appear automatically.
- [ ] Existing diagnostics and monitoring functions remain unchanged.
- [ ] No additional system permissions are required.
- [ ] Application builds successfully.

FINAL DESIGN PRINCIPLE:

Replace persistent warning panels with compact, contextual information icons and on-demand floating popups.

Keep the main interface clean, compact, and focused on actual device information while ensuring that every technical warning and safety explanation remains accessible whenever the user needs it.

This is a UI/UX refactoring task, not a modification of the underlying diagnostic or hardware monitoring engines.


REMOVE MONITORING MODE BUTTONS ONLY

Modify the Device Monitor interface according to the following precise requirements.

1. Remove Only Three Monitoring Mode Buttons

Remove these three UI buttons from the System Monitor section:

- Low Impact
- Balanced
- Real-Time

Do not remove the entire System Monitor section.

Do not remove:

- System Monitor title.
- Last Updated timestamp.
- Sampling interval information.
- Active Monitoring status.
- System Monitor refresh button.

Keep the remaining System Monitor interface intact.

2. Preserve Automatic Monitoring

Remove the user-selectable monitoring mode controls while keeping the underlying monitoring engine fully operational.

Implement one internally managed default monitoring configuration.

Requirements:

- Automatically monitor CPU, GPU, Memory, and Storage.
- Maintain an adaptive sampling interval.
- Continue monitoring without requiring manual mode selection.
- Suspend unnecessary UI updates when the Device Monitor page is inactive.
- Resume monitoring when the page becomes active.
- Avoid unnecessary CPU usage and battery consumption.

The sampling interval must be managed internally and must not depend on the removed buttons.

3. Preserve and Improve CPU Visualization

Continue implementing the CPU Frequency Activity visualization.

Calculate:

"Frequency Ratio (%) = (Sum of Current Online Core Frequencies / Sum of Maximum Online Core Frequencies) × 100"

Display:

- Current Total Frequency.
- Maximum Total Frequency.
- Aggregate Frequency Ratio.
- Individual Core Frequency.
- Individual Core Frequency Ratio.
- Historical Frequency Activity Graph.

Use actual hardware measurements only.

Clearly distinguish frequency-based activity from actual CPU utilization.

4. Preserve Existing Functions

Do not modify or remove:

- CPU monitoring.
- GPU monitoring.
- Memory monitoring.
- Storage monitoring.
- Running Applications.
- Battery monitoring.
- System Monitor refresh functionality.
- Existing navigation.

5. Acceptance Criteria

- [ ] Low Impact button removed.
- [ ] Balanced button removed.
- [ ] Real-Time button removed.
- [ ] System Monitor section remains visible.
- [ ] Last Updated information remains visible.
- [ ] Sampling interval information remains visible.
- [ ] Active Monitoring status remains visible.
- [ ] System Monitor refresh button remains functional.
- [ ] Automatic monitoring continues working.
- [ ] CPU frequency visualization remains functional.
- [ ] No unrelated functionality is removed.

IMPORTANT: This is a targeted UI modification. Remove ONLY the three monitoring mode buttons. Preserve the entire monitoring interface and its underlying monitoring engine.