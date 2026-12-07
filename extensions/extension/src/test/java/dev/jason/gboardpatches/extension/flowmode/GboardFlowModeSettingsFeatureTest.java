package dev.jason.gboardpatches.extension.flowmode;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserManager;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class GboardFlowModeSettingsFeatureTest {
    private Context context;
    private SharedPreferences preferences;
    private GboardPatchesSettingsContract.FeatureHost host;
    private GboardFlowModeSettingsFeature feature;
    private final AtomicInteger refreshes = new AtomicInteger();

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(context.getSystemService(UserManager.class)).setUserUnlocked(true);
        preferences = GboardPatchesSettings.preferences(context);
        preferences.edit().clear().commit();
        host = (GboardPatchesSettingsContract.FeatureHost) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] { GboardPatchesSettingsContract.Host.class },
                (proxy, method, args) -> {
                    if ("getContext".equals(method.getName())) return context;
                    if ("refresh".equals(method.getName())) refreshes.incrementAndGet();
                    if ("submit".equals(method.getName())) ((GboardPatchesSettingsContract.Intent) args[0])
                            .apply((GboardPatchesSettingsContract.Host) proxy);
                    return null;
                });
        feature = new GboardFlowModeSettingsFeature(context);
    }

    @Test
    public void engineOffShowsHintAndOneTapActionEnablingBoth() {
        GboardPatchesSettingsContract.Screen screen = feature.buildScreenForState(
                host, context, preferences, 35, true, false, false, 60);
        var items = screen.getSections().get(0).getItems();
        assertEquals(4, items.size());
        assertTrue(items.get(1) instanceof GboardPatchesSettingsContract.CommandRow);
        var enableBoth = (GboardPatchesSettingsContract.CommandRow) items.get(1);
        var hapticsToggle = (GboardPatchesSettingsContract.ToggleRow) items.get(2);
        var intensitySlider = (GboardPatchesSettingsContract.SliderRow) items.get(3);
        assertFalse(hapticsToggle.isEnabled());
        assertFalse(intensitySlider.isEnabled());

        enableBoth.getAction().run();
        assertTrue(Boolean.TRUE.equals(GboardPatchesSettings.readKeypressHapticsEnabled(context)));
        assertTrue(GboardFlowModeSettings.readHapticsEnabled(preferences));
        assertTrue(refreshes.get() >= 1);
    }

    @Test
    public void sliderEnabledOnlyWhenAnimationEngineAndFlowHapticsAreAllOn() {
        GboardPatchesSettingsContract.Screen offScreen = feature.buildScreenForState(
                host, context, preferences, 35, true, true, false, 60);
        var offItems = offScreen.getSections().get(0).getItems();
        assertEquals(3, offItems.size());
        assertTrue(((GboardPatchesSettingsContract.ToggleRow) offItems.get(1)).isEnabled());
        assertFalse(((GboardPatchesSettingsContract.SliderRow) offItems.get(2)).isEnabled());

        GboardPatchesSettingsContract.Screen onScreen = feature.buildScreenForState(
                host, context, preferences, 35, true, true, true, 60);
        var onItems = onScreen.getSections().get(0).getItems();
        assertEquals(3, onItems.size());
        assertTrue(((GboardPatchesSettingsContract.ToggleRow) onItems.get(1)).isEnabled());
        assertTrue(((GboardPatchesSettingsContract.SliderRow) onItems.get(2)).isEnabled());
    }

    @Test
    public void belowApi34DisablesFlowHapticsAndSlider() {
        GboardPatchesSettingsContract.Screen api33 = feature.buildScreenForState(
                host, context, preferences, 33, true, true, false, 60);
        var items = api33.getSections().get(0).getItems();
        assertEquals(3, items.size());
        assertFalse(((GboardPatchesSettingsContract.ToggleRow) items.get(1)).isEnabled());
        assertFalse(((GboardPatchesSettingsContract.SliderRow) items.get(2)).isEnabled());
    }
}
