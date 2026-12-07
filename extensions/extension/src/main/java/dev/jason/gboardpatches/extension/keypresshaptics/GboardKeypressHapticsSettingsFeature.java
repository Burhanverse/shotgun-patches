package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.os.Build;
import android.util.Log;
import java.util.Arrays;
import java.util.Collections;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.flowmode.GboardFlowModeSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesIcons;
import dev.jason.gboardpatches.extension.keypresshaptics.GboardKeypressHapticsSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesFeatureAvailability;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

public final class GboardKeypressHapticsSettingsFeature
        implements GboardPatchesSettingsContract.Feature {
    private final String title;
    private final String summary;
    private final String entrySummary;
    private final String badge;
    private final String section;
    private final String errorTitle;
    private final String errorSummary;

    public GboardKeypressHapticsSettingsFeature(Context context) {
        title = text(context, R.string.gboard_patches_keypress_haptics_title);
        summary = text(context, R.string.gboard_patches_keypress_haptics_summary);
        entrySummary = text(context, R.string.gboard_patches_keypress_haptics_entry_summary);
        badge = text(context, R.string.gboard_patches_header_badge);
        section = text(context, R.string.gboard_patches_flag_patch_section_feature);
        errorTitle = text(context, R.string.gboard_patches_flag_patch_error_title);
        errorSummary = text(context, R.string.gboard_patches_flag_patch_error_summary);
    }

    @Override public String getEntryTitle() { return title; }
    @Override public String getEntrySummary() { return entrySummary; }
    @Override public int getEntryIcon() { return GboardPatchesIcons.BOLT; }
    @Override public String getEntryTone() { return "teal"; }

    @Override public boolean isAvailable(Context context) {
        return GboardPatchesFeatureAvailability.hasFeature(context,
                GboardPatchesFeatureAvailability.FEATURE_KEYPRESS_HAPTICS);
    }

    @Override public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        try {
            Context context = host == null ? null : host.getContext();
            if (context == null) return unavailableScreen();
            Boolean setting = GboardPatchesSettings.readKeypressHapticsEnabled(context);
            GboardKeypressHapticsBackend configuredBackend =
                    GboardPatchesSettings.readKeypressHapticsBackend(context);
            GboardKeypressHapticsSupport.Capabilities capabilities =
                    GboardKeypressHapticsSupport.probe(context);
            GboardKeypressHapticsBackend resolvedBackend = GboardKeypressHapticsEngine.resolveBackend(
                    configuredBackend, capabilities, Build.VERSION.SDK_INT);

            String yes = text(context, R.string.gboard_patches_keypress_haptics_yes);
            String no = text(context, R.string.gboard_patches_keypress_haptics_no);
            String capabilitySummary = String.format(
                    java.util.Locale.getDefault(),
                    text(context, R.string.gboard_patches_keypress_haptics_capability_summary),
                    capabilities.hasAmplitudeControl ? yes : no,
                    capabilities.supportsPrimitiveClick ? yes : no,
                    backendLabel(context, resolvedBackend));
            String overrideNote = text(context,
                    R.string.gboard_patches_keypress_haptics_system_override_note);
            String toggleSummary = capabilitySummary + "\n" + overrideNote;

            GboardPatchesSettingsContract.ToggleRow toggleRow =
                    new GboardPatchesSettingsContract.ToggleRow(
                            title, toggleSummary, setting != null, Boolean.TRUE.equals(setting),
                            value -> {
                                if (!GboardPatchesSettings.writeKeypressHapticsEnabled(context, value)) {
                                    GboardPatchesSettingsContract.refresh(host);
                                }
                            });
            toggleRow.setRestartRequired(GboardKeypressHapticsSettings.PREF_KEY_ENABLED);

            String backendTitle = text(context,
                    R.string.gboard_patches_keypress_haptics_backend_title);
            String backendSummary = text(context,
                    R.string.gboard_patches_keypress_haptics_backend_summary);
            String[] backendLabels = new String[] {
                    text(context, R.string.gboard_patches_keypress_haptics_backend_auto),
                    text(context, R.string.gboard_patches_keypress_haptics_backend_oneshot),
                    text(context, R.string.gboard_patches_keypress_haptics_backend_primitive),
                    text(context, R.string.gboard_patches_keypress_haptics_backend_predefined)
            };
            String[] backendValues = new String[] {
                    GboardKeypressHapticsBackend.AUTO.storageValue(),
                    GboardKeypressHapticsBackend.ONESHOT.storageValue(),
                    GboardKeypressHapticsBackend.PRIMITIVE.storageValue(),
                    GboardKeypressHapticsBackend.PREDEFINED.storageValue()
            };
            GboardPatchesSettingsContract.SelectorRow backendRow =
                    new GboardPatchesSettingsContract.SelectorRow(
                            backendTitle,
                            backendSummary,
                            backendLabel(context, configuredBackend),
                            setting != null,
                            () -> GboardPatchesSettingsContract.showChoiceDialog(
                                    host,
                                    backendTitle,
                                    backendLabels,
                                    backendValues,
                                    configuredBackend.storageValue(),
                                    null,
                                    null,
                                    selected -> {
                                        GboardPatchesSettings.writeKeypressHapticsBackend(
                                                context,
                                                GboardKeypressHapticsBackend.fromStorage(selected));
                                        GboardPatchesSettingsContract.refresh(host);
                                    }));

            GboardPatchesSettingsContract.CommandRow testRow =
                    new GboardPatchesSettingsContract.CommandRow(
                            text(context, R.string.gboard_patches_keypress_haptics_test_title),
                            text(context, R.string.gboard_patches_keypress_haptics_test_summary),
                            capabilities.hasVibrator,
                            () -> GboardKeypressHapticsEngine.playSampleSequence(
                                    context, configuredBackend));

            boolean flowAnim = GboardFlowModeSettings.readEnabled(context);
            boolean flowHaptics = GboardFlowModeSettings.readHapticsEnabled(context);
            int flowIntensity = GboardFlowModeSettings.readHapticsIntensity(context);
            String flowStatusSummary = (Boolean.TRUE.equals(setting) && flowAnim && flowHaptics)
                    ? String.format(
                            java.util.Locale.getDefault(),
                            text(context, R.string.gboard_patches_keypress_haptics_flow_status_active),
                            flowIntensity)
                    : text(context, R.string.gboard_patches_keypress_haptics_flow_status_inactive);
            GboardPatchesSettingsContract.InfoRow flowStatusRow =
                    new GboardPatchesSettingsContract.InfoRow(
                            text(context, R.string.gboard_patches_keypress_haptics_flow_status_title),
                            flowStatusSummary,
                            true);

            return new GboardPatchesSettingsContract.Screen(title, badge, title, summary,
                    Collections.emptyList(),
                    Collections.singletonList(new GboardPatchesSettingsContract.Section(section,
                            Arrays.asList(toggleRow, backendRow, testRow, flowStatusRow))),
                    GboardPatchesSettingsContract.RefreshPolicy.none(),
                    GboardPatchesSettingsContract.PanelStyle.FLAT);
        } catch (Throwable unavailable) {
            try { Log.w("GboardPatches", "Failed to render keypress haptics settings", unavailable); }
            catch (Throwable ignored) { /* The unavailable screen remains the fallback. */ }
            return unavailableScreen();
        }
    }

    private static String backendLabel(Context context, GboardKeypressHapticsBackend backend) {
        switch (backend) {
            case ONESHOT:
                return text(context, R.string.gboard_patches_keypress_haptics_backend_oneshot);
            case PRIMITIVE:
                return text(context, R.string.gboard_patches_keypress_haptics_backend_primitive);
            case PREDEFINED:
                return text(context, R.string.gboard_patches_keypress_haptics_backend_predefined);
            case AUTO:
            default:
                return text(context, R.string.gboard_patches_keypress_haptics_backend_auto);
        }
    }

    private GboardPatchesSettingsContract.Screen unavailableScreen() {
        return new GboardPatchesSettingsContract.Screen(title, badge, title, summary,
                Collections.singletonList(new GboardPatchesSettingsContract.StatusBlock(
                        errorTitle, errorSummary, GboardPatchesSettingsContract.StatusTone.WARNING)),
                Collections.emptyList());
    }

    private static String text(Context context, int id) {
        return GboardSettingsText.get(context, id);
    }
}
