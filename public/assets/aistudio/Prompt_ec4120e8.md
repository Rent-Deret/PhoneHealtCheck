Perform a complete audit of the existing Device Monitor implementation before making any changes.

IMPORTANT: THIS IS AN AUDIT-ONLY PHASE. DO NOT MODIFY, DELETE, REFACTOR, OR REPLACE ANY SOURCE CODE.

Primary Objective

Evaluate the current CPU, GPU, and Memory/RAM monitoring architecture and identify opportunities to consolidate the monitoring experience into a single, compact, unified dashboard.

The current interface uses separate Overview, CPU, GPU, and Memory tabs. This creates unnecessary navigation and requires users to perform multiple interactions to access related device information.

The intended direction is a unified monitoring interface with all major hardware monitoring information accessible from one scrollable screen.

1. CPU Monitoring Audit

Inspect all existing CPU monitoring implementations.

Specifically investigate:

- CPU frequency monitoring.
- Current and maximum CPU frequency.
- Aggregate CPU frequency.
- Per-core frequency monitoring.
- Clock scaling ratio.
- Historical frequency activity graph.
- Existing CPU utilization implementation.
- CPU monitoring refresh intervals.

Investigate Android SELinux restrictions affecting "/proc/stat" access on non-root devices.

IMPORTANT:
CPU frequency must become the primary CPU activity measurement.

Do not assume conventional CPU utilization percentages are available.

Determine whether CPU frequency changes can reliably represent clock scaling activity and how to present this information without misleading users.

Identify any duplicated CPU collectors, timers, calculations, or UI components.

2. GPU Monitoring Audit

Inspect:

- GPU identification and model information.
- GPU frequency availability.
- Current and maximum GPU frequency.
- GPU utilization availability.
- GPU temperature availability.
- GPU historical monitoring.
- Android vendor-specific GPU interfaces.

Determine which metrics can genuinely be measured on non-root Android devices.

Do not assume GPU utilization or temperature is accessible on every device.

3. Memory/RAM Monitoring Audit

Inspect:

- Total physical RAM.
- Available RAM.
- Used RAM.
- Memory usage percentage.
- Cached and reclaimable memory, if available.
- Memory monitoring refresh interval.
- Existing memory graphs and UI components.

Identify duplicated calculations and opportunities for a more compact presentation.

4. UI/UX Architecture Audit

Inspect the existing:

- Overview tab.
- CPU tab.
- GPU tab.
- Memory tab.
- Monitoring cards.
- Navigation components.
- Refresh buttons.
- Monitoring status indicators.
- Dark and light themes.

Determine which components can be consolidated without losing functionality.

Identify unnecessary navigation, repeated information, excessive card spacing, and redundant refresh controls.

5. Performance and Resource Audit

Check:

- Number of background monitoring processes.
- Number of independent polling timers.
- Data collection intervals.
- Battery consumption implications.
- Memory allocations.
- UI rendering frequency.
- Screen lifecycle handling.
- Potential duplicated monitoring requests.

Determine whether CPU, GPU, and RAM monitoring can share a centralized monitoring controller while maintaining independent data sources and refresh capabilities.

6. Required Audit Report

Provide:

1. Current architecture overview.
2. Relevant source files and classes.
3. Existing CPU, GPU, and RAM data sources.
4. Metrics that are genuinely available.
5. Metrics restricted by Android or vendor limitations.
6. Duplicate monitoring logic.
7. Current UI navigation structure.
8. Recommended unified dashboard structure.
9. Recommended monitoring architecture.
10. Files requiring modification.
11. Potential regression risks.
12. Recommended implementation sequence.

FINAL INSTRUCTION:

Stop after presenting the audit report.

Wait for explicit user approval before modifying any source code.

Based on the previously completed audit and after receiving explicit implementation approval, redesign the Device Monitor interface into a unified, compact hardware monitoring dashboard.

1. Main Design Objective

Consolidate CPU, GPU, and Memory/RAM monitoring into one unified scrollable screen.

The current separate navigation tabs:

- Overview
- CPU
- GPU
- Memory

should no longer be required for accessing individual hardware monitoring information.

Replace this navigation structure with a single integrated monitoring dashboard.

Users should be able to inspect CPU, GPU, and RAM information without repeatedly switching between tabs.

Do not remove useful monitoring capabilities.

2. Unified Dashboard Structure

Organize the screen into three primary monitoring sections:

A. CPU Performance

CPU frequency must be the primary CPU activity indicator.

Display:

- CPU model and architecture.
- Number of logical CPU cores.
- Online CPU cores.
- Current aggregate frequency.
- Maximum aggregate frequency.
- Current frequency per core.
- Maximum frequency per core.
- Clock scaling ratio.
- Historical CPU frequency activity graph.

IMPORTANT:

Conventional CPU utilization based on "/proc/stat" is currently restricted by Android SELinux on the target non-root device.

Therefore:

- Do not make conventional CPU utilization the primary measurement.
- Do not fabricate CPU utilization percentages.
- Do not derive CPU utilization directly from frequency.
- Present frequency activity and clock scaling as separate, clearly labeled concepts.
- If conventional CPU utilization remains unavailable, show a compact informational status instead of a large unavailable card.

Use an accurate label such as:

"CPU Frequency Activity"

Avoid presenting frequency scaling percentages as actual CPU workload percentages.

B. GPU Performance

Integrate GPU monitoring into the same dashboard.

Display available information:

- GPU model.
- Current GPU frequency.
- Maximum GPU frequency.
- GPU utilization, if accessible.
- GPU temperature, if accessible.
- Historical GPU frequency or utilization graph, where supported.

Do not fabricate unavailable GPU information.

When a metric cannot be accessed, use a compact unavailable indicator without wasting significant screen space.

C. Memory / RAM Monitoring

Integrate RAM monitoring into the same dashboard.

Display:

- Total physical RAM.
- Used RAM.
- Available RAM.
- RAM utilization percentage.
- Memory usage visualization.
- Cached memory, if available.

Use a compact horizontal usage bar or equivalent visualization.

Avoid unnecessary detailed cards for simple memory information.

3. UI Layout and Visual Hierarchy

Design a single vertically scrollable dashboard.

Recommended order:

1. Compact monitoring status and refresh controls.
2. CPU Performance section.
3. GPU Performance section.
4. Memory/RAM section.
5. Additional hardware information when relevant.

Each section should use compact cards or grouped panels.

Avoid excessive vertical spacing, oversized cards, and redundant headings.

Use a consistent visual hierarchy:

- Section title.
- Primary measurement.
- Secondary metrics.
- Compact historical graph.
- Optional technical details.

Keep the existing visual identity, including:

- Dark theme.
- Light theme.
- Existing typography.
- Cyan/blue monitoring accents.
- Rounded panels.
- Existing icon style.

The result should feel like one cohesive hardware monitoring dashboard rather than three independent applications.

4. Interaction and Navigation Simplification

Reduce unnecessary interactions.

Requirements:

- Remove the need for separate CPU, GPU, and Memory navigation tabs.
- Make all major hardware metrics visible through vertical scrolling.
- Use expandable technical details only when additional information is necessary.
- Keep advanced per-core CPU information accessible without creating another primary navigation tab.
- Avoid excessive buttons and repeated refresh controls.
- Maintain one clear global monitoring status.
- Preserve manual refresh functionality.

Do not introduce unnecessary nested menus.

5. Monitoring Architecture

Optimize the monitoring architecture without compromising measurement accuracy.

Requirements:

- Use a centralized monitoring coordinator where appropriate.
- Maintain independent data collectors for CPU, GPU, and RAM.
- Reuse existing collectors whenever possible.
- Eliminate duplicate polling timers.
- Avoid unnecessary background processing.
- Maintain the existing 1.5-second monitoring interval unless the audit demonstrates that another interval is more appropriate.
- Prevent duplicate collection requests.
- Handle screen lifecycle correctly.
- Stop unnecessary monitoring when the screen is no longer active, unless background monitoring is explicitly required by existing functionality.

6. Data Accuracy and Android Compatibility

The application must remain compatible with non-root Android devices.

Respect:

- Android SELinux restrictions.
- Vendor-specific hardware interfaces.
- Android API limitations.
- CPU frequency sysfs access restrictions.
- GPU driver interface availability.
- Memory information API availability.

Never replace actual hardware readings with invented values.

Clearly distinguish:

- Measured.
- Calculated.
- Estimated.
- Unavailable.

Only show metrics supported by actual data sources.

7. Regression Prevention

Preserve:

- Existing monitoring data collection functionality.
- Device identification.
- Manual refresh.
- Automatic monitoring.
- Dark/light theme switching.
- Existing hardware diagnostics.
- Battery monitoring.
- Tests.
- Repair.
- Home navigation.

Do not modify unrelated application modules.

Do not blindly delete existing monitoring implementations before verifying that their functionality has been migrated.

8. Final Validation

After implementation:

- Verify all CPU readings.
- Verify per-core frequency calculations.
- Verify CPU clock scaling ratio.
- Verify GPU data availability.
- Verify RAM calculations.
- Verify monitoring refresh synchronization.
- Verify scrolling and layout behavior.
- Verify dark/light theme.
- Verify that no old CPU/GPU/Memory tab navigation remains unnecessarily.
- Check for duplicate polling.
- Build the application.
- Fix implementation-related compilation errors.

9. Final Deliverables

Provide:

1. List of modified files.
2. Summary of the new monitoring architecture.
3. Description of the unified dashboard.
4. List of preserved hardware metrics.
5. List of unavailable metrics and their technical reasons.
6. Performance optimization results.
7. Build results.
8. Screenshots of the redesigned Device Monitor.

IMPORTANT: Prioritize functional correctness, measurement accuracy, compact UX, and minimal code changes. Do not perform unrelated refactoring.