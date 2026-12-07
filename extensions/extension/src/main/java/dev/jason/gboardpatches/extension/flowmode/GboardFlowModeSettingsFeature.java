package dev.jason.gboardpatches.extension.flowmode;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.keypresshaptics.GboardKeypressHapticsEngine;
import dev.jason.gboardpatches.extension.keypresshaptics.GboardKeypressHapticsRuntime;
import dev.jason.gboardpatches.extension.settings.GboardPatchesFeatureAvailability;
import dev.jason.gboardpatches.extension.settings.GboardPatchesIcons;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

public final class GboardFlowModeSettingsFeature
        implements GboardPatchesSettingsContract.Feature {
    private static final String TAG = "GboardPatches";
    private static final String PREVIEW_VIDEO =
            "settings-previews/keyboard/gboard_flow_mode_enabled_preview.mp4";

    private final String entryTitle;
    private final String entrySummary;
    private final String headerBadge;
    private final String errorTitle;
    private final String errorSummary;
    private final String sectionTitle;
    private final String enabledTitle;
    private final String enabledSummary;

    public GboardFlowModeSettingsFeature(Context context) {
        this(
                text(context, R.string.gboard_patches_flow_mode_title),
                text(context, R.string.gboard_patches_flow_mode_summary),
                text(context, R.string.gboard_patches_header_badge),
                text(context, R.string.gboard_patches_flow_mode_error_title),
                text(context, R.string.gboard_patches_flow_mode_error_summary),
                text(context, R.string.gboard_patches_flow_mode_section),
                text(context, R.string.gboard_patches_flow_mode_enabled_title),
                text(context, R.string.gboard_patches_flow_mode_enabled_summary));
    }

    GboardFlowModeSettingsFeature(
            String entryTitle,
            String entrySummary,
            String headerBadge,
            String errorTitle,
            String errorSummary,
            String sectionTitle,
            String enabledTitle,
            String enabledSummary) {
        this.entryTitle = entryTitle;
        this.entrySummary = entrySummary;
        this.headerBadge = headerBadge;
        this.errorTitle = errorTitle;
        this.errorSummary = errorSummary;
        this.sectionTitle = sectionTitle;
        this.enabledTitle = enabledTitle;
        this.enabledSummary = enabledSummary;
    }

    @Override
    public String getEntryTitle() {
        return entryTitle;
    }

    @Override
    public String getEntrySummary() {
        return entrySummary;
    }

    @Override
    public int getEntryIcon() {
        return GboardPatchesIcons.BOLT;
    }

    @Override
    public boolean isAvailable(Context context) {
        return GboardPatchesFeatureAvailability.hasFeature(
                context,
                GboardPatchesFeatureAvailability.FEATURE_FLOW_MODE_ANIMATION);
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        try {
            if (host == null || host.getContext() == null) {
                return buildErrorScreen();
            }
            Context context = host.getContext();
            SharedPreferences preferences = GboardPatchesSettings.preferences(context);
            GboardFlowModeSettings.ensureDefault(preferences);
            boolean animationEnabled = GboardFlowModeSettings.readEnabled(preferences);
            boolean engineEnabled = Boolean.TRUE.equals(
                    GboardPatchesSettings.readKeypressHapticsEnabled(context));
            boolean flowHapticsEnabled = GboardFlowModeSettings.readHapticsEnabled(preferences);
            int flowIntensity = GboardFlowModeSettings.readHapticsIntensity(preferences);
            return buildScreenForState(
                    host,
                    context,
                    preferences,
                    Build.VERSION.SDK_INT,
                    animationEnabled,
                    engineEnabled,
                    flowHapticsEnabled,
                    flowIntensity);
        } catch (Throwable throwable) {
            try {
                Log.w(TAG, "Failed to render hyperspeed typing animation settings", throwable);
            } catch (Throwable ignored) {
            }
            return buildErrorScreen();
        }
    }

    GboardPatchesSettingsContract.Screen buildScreenForState(
            boolean enabled,
            GboardPatchesSettingsContract.ToggleAction toggleAction) {
        return new GboardPatchesSettingsContract.Screen(
                entryTitle,
                headerBadge,
                entryTitle,
                "",
                Collections.emptyList(),
                Collections.singletonList(new GboardPatchesSettingsContract.Section(
                        sectionTitle,
                        Collections.singletonList(new GboardPatchesSettingsContract.ToggleRow(
                                enabledTitle,
                                enabledSummary,
                                true,
                                enabled,
                                toggleAction,
                                buildPreview())))),
                GboardPatchesSettingsContract.RefreshPolicy.none(),
                GboardPatchesSettingsContract.PanelStyle.FLAT);
    }

    GboardPatchesSettingsContract.Screen buildScreenForState(
            GboardPatchesSettingsContract.FeatureHost host,
            Context context,
            SharedPreferences preferences,
            int sdkInt,
            boolean animationEnabled,
            boolean engineEnabled,
            boolean flowHapticsEnabled,
            int flowIntensity) {
        boolean apiSupported = sdkInt >= GboardKeypressHapticsEngine.MIN_ENGINE_SDK;
        List<GboardPatchesSettingsContract.Row> rows = new ArrayList<>();

        rows.add(new GboardPatchesSettingsContract.ToggleRow(
                enabledTitle,
                enabledSummary,
                true,
                animationEnabled,
                enabled -> {
                    GboardFlowModeSettings.writeEnabled(context, preferences, enabled);
                    GboardPatchesSettingsContract.refresh(host);
                },
                buildPreview()));

        if (apiSupported && animationEnabled && !engineEnabled) {
            rows.add(new GboardPatchesSettingsContract.CommandRow(
                    text(context, R.string.gboard_patches_flow_mode_haptics_enable_both_title),
                    text(context, R.string.gboard_patches_flow_mode_haptics_enable_both_summary),
                    true,
                    () -> {
                        GboardPatchesSettings.writeKeypressHapticsEnabled(context, true);
                        GboardFlowModeSettings.writeHapticsEnabled(preferences, true);
                        GboardKeypressHapticsRuntime.onSettingsChanged(context);
                        GboardPatchesSettingsContract.refresh(host);
                    }));
        }

        String hapticsSummary;
        if (!apiSupported) {
            hapticsSummary = text(context, R.string.gboard_patches_flow_mode_haptics_requires_api34);
        } else if (!animationEnabled) {
            hapticsSummary = text(context, R.string.gboard_patches_flow_mode_haptics_requires_animation);
        } else if (!engineEnabled) {
            hapticsSummary = text(context, R.string.gboard_patches_flow_mode_haptics_requires_engine);
        } else {
            hapticsSummary = text(context, R.string.gboard_patches_flow_mode_haptics_summary);
        }

        boolean hapticsToggleEnabled = apiSupported && animationEnabled && engineEnabled;
        rows.add(new GboardPatchesSettingsContract.ToggleRow(
                text(context, R.string.gboard_patches_flow_mode_haptics_title),
                hapticsSummary,
                hapticsToggleEnabled,
                flowHapticsEnabled,
                enabled -> {
                    GboardFlowModeSettings.writeHapticsEnabled(preferences, enabled);
                    GboardKeypressHapticsRuntime.onSettingsChanged(context);
                    GboardPatchesSettingsContract.refresh(host);
                }));

        boolean sliderEnabled = hapticsToggleEnabled && flowHapticsEnabled;
        GboardPatchesSettingsContract.SliderRow intensityRow =
                new GboardPatchesSettingsContract.SliderRow(
                        text(context, R.string.gboard_patches_flow_mode_haptics_intensity_title),
                        text(context, R.string.gboard_patches_flow_mode_haptics_intensity_summary),
                        sliderEnabled,
                        flowIntensity,
                        GboardFlowModeSettings.MIN_HAPTICS_INTENSITY,
                        GboardFlowModeSettings.MAX_HAPTICS_INTENSITY,
                        GboardFlowModeSettings.STEP_HAPTICS_INTENSITY,
                        "%",
                        value -> {
                            GboardFlowModeSettings.writeHapticsIntensity(preferences, value);
                            GboardKeypressHapticsRuntime.onSettingsChanged(context);
                        });
        intensityRow.setDefaultValue(
                GboardFlowModeSettings.DEFAULT_HAPTICS_INTENSITY,
                text(context, R.string.gboard_patches_flow_mode_haptics_intensity_reset));
        intensityRow.setPreviewAction(
                value -> GboardKeypressHapticsEngine.playFlowPreviewSequence(context, value));
        rows.add(intensityRow);

        return new GboardPatchesSettingsContract.Screen(
                entryTitle,
                headerBadge,
                entryTitle,
                "",
                Collections.emptyList(),
                Collections.singletonList(new GboardPatchesSettingsContract.Section(
                        sectionTitle,
                        rows)),
                GboardPatchesSettingsContract.RefreshPolicy.none(),
                GboardPatchesSettingsContract.PanelStyle.FLAT);
    }

    private GboardPatchesSettingsContract.PreviewSpec buildPreview() {
        return new GboardPatchesSettingsContract.PreviewSpec(
                entryTitle,
                "",
                GboardPatchesSettingsContract.PreviewLayout.STACKED,
                GboardPatchesSettingsContract.PreviewVideo.fromAsset(PREVIEW_VIDEO, ""));
    }

    private GboardPatchesSettingsContract.Screen buildErrorScreen() {
        return new GboardPatchesSettingsContract.Screen(
                entryTitle,
                headerBadge,
                entryTitle,
                "",
                Collections.singletonList(new GboardPatchesSettingsContract.StatusBlock(
                        errorTitle,
                        errorSummary,
                        GboardPatchesSettingsContract.StatusTone.WARNING)),
                Collections.emptyList());
    }

    private static String text(Context context, int resourceId) {
        return GboardSettingsText.get(context, resourceId);
    }
}
