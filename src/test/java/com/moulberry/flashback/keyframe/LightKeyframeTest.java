package com.moulberry.flashback.keyframe;

import com.moulberry.flashback.FlashbackGson;
import com.moulberry.flashback.compat.irlights.GlobalLightSettingsData;
import com.moulberry.flashback.compat.irlights.LightKeyframeData;
import com.moulberry.flashback.keyframe.change.KeyframeChange;
import com.moulberry.flashback.keyframe.change.KeyframeChangeLight;
import com.moulberry.flashback.keyframe.change.KeyframeChangeLightGlobals;
import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.keyframe.impl.LightGlobalsKeyframe;
import com.moulberry.flashback.keyframe.impl.LightKeyframe;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.keyframe.types.LightGlobalsKeyframeType;
import com.moulberry.flashback.keyframe.types.LightKeyframeType;
import com.moulberry.flashback.state.KeyframeTrack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LightKeyframeTest {

    @BeforeAll
    static void registerTypes() {
        KeyframeRegistry.register(LightKeyframeType.INSTANCE);
        KeyframeRegistry.register(LightGlobalsKeyframeType.INSTANCE);
    }

    private static LightKeyframeData sampleSpot(String uid, double x, float r, float intensity, float dirX, float dirY, float dirZ) {
        LightKeyframeData d = new LightKeyframeData();
        d.uid = uid;
        d.name = "Hero Spot";
        d.isSpot = true;
        d.enabled = true;
        d.x = x; d.y = 64.5; d.z = -12.25;
        d.dirX = dirX; d.dirY = dirY; d.dirZ = dirZ;
        d.r = r; d.g = 0.5f; d.b = 0.25f; d.a = 0.9f;
        d.intensity = intensity;
        d.radius = 8f;
        d.range = 24f;
        d.outerAngleDeg = 45f;
        d.innerAngleDeg = 20f;
        d.beamStrength = 2.5f;
        d.anisotropy = 0.6f;
        d.vlDensity = 0.12f;
        d.bulbSize = 0.4f;
        d.entitiesOnly = false;
        d.blocksOnly = true;
        d.shadows = true;
        d.cookie = "window.png";
        d.cookieRotation = 1.25f;
        d.cookieScale = 1.5f;
        d.cookieInvert = true;
        d.sanitize();
        return d;
    }

    @Test
    void lightKeyframeGsonRoundTripPreservesAllProperties() {
        LightKeyframeData orig = sampleSpot("light-uid-1", 10.5, 0.8f, 5.5f, 0f, -1f, 0f);
        LightKeyframe kf = new LightKeyframe(orig, InterpolationType.EASE_IN_OUT);

        String json = FlashbackGson.COMPRESSED.toJson(kf, Keyframe.class);
        Keyframe restoredRaw = FlashbackGson.COMPRESSED.fromJson(json, Keyframe.class);

        assertInstanceOf(LightKeyframe.class, restoredRaw);
        LightKeyframe restored = (LightKeyframe) restoredRaw;
        assertEquals(InterpolationType.EASE_IN_OUT, restored.interpolationType());
        LightKeyframeData d = restored.data;
        assertEquals("light-uid-1", d.uid);
        assertEquals("Hero Spot", d.name);
        assertTrue(d.isSpot);
        assertTrue(d.enabled);
        assertEquals(10.5, d.x, 1e-6);
        assertEquals(64.5, d.y, 1e-6);
        assertEquals(-12.25, d.z, 1e-6);
        assertEquals(0.8f, d.r, 1e-5f);
        assertEquals(5.5f, d.intensity, 1e-5f);
        assertEquals(24f, d.range, 1e-5f);
        assertEquals(45f, d.outerAngleDeg, 1e-5f);
        assertEquals(20f, d.innerAngleDeg, 1e-5f);
        assertEquals(2.5f, d.beamStrength, 1e-5f);
        assertEquals(0.6f, d.anisotropy, 1e-5f);
        assertEquals(0.12f, d.vlDensity, 1e-5f);
        assertEquals(0.4f, d.bulbSize, 1e-5f);
        assertTrue(d.blocksOnly);
        assertTrue(d.shadows);
        assertEquals("window.png", d.cookie);
        assertEquals(1.25f, d.cookieRotation, 1e-5f);
        assertEquals(1.5f, d.cookieScale, 1e-5f);
        assertTrue(d.cookieInvert);
    }

    @Test
    void lightKeyframePackUnpackRoundTrip() {
        LightKeyframeData orig = sampleSpot("pack-uid", -12345.75, 0.3f, 12.0f, 0.6f, -0.8f, 0f);
        Object[] tuple = orig.packTuple();
        LightKeyframeData unpacked = LightKeyframeData.unpackTuple(tuple);
        assertNotNull(unpacked);
        assertEquals(orig.uid, unpacked.uid);
        assertEquals(orig.name, unpacked.name);
        assertEquals(orig.cookie, unpacked.cookie);
        assertEquals(orig.x, unpacked.x, 1e-9);
        assertEquals(orig.dirX, unpacked.dirX, 1e-5f);
        assertEquals(orig.dirY, unpacked.dirY, 1e-5f);
        assertEquals(orig.cookieRotation, unpacked.cookieRotation, 1e-5f);
        assertEquals(orig.cookieScale, unpacked.cookieScale, 1e-5f);
        assertEquals(orig.cookieInvert, unpacked.cookieInvert);
        assertEquals(orig.blocksOnly, unpacked.blocksOnly);
        assertEquals(orig.enabled, unpacked.enabled);
    }

    @Test
    void lightTrackInterpolatesAndClampsOutsideRange() {
        KeyframeTrack track = new KeyframeTrack(LightKeyframeType.INSTANCE);
        track.targetLightUid = "spot-1";

        LightKeyframeData a = sampleSpot("spot-1", 0.0, 0.0f, 2.0f, 1f, 0f, 0f);
        LightKeyframeData b = sampleSpot("spot-1", 10.0, 1.0f, 8.0f, 0f, 0f, 1f);
        b.cookieRotation = 5.25f;

        track.keyframesByTick.put(10, new LightKeyframe(a, InterpolationType.LINEAR));
        track.keyframesByTick.put(30, new LightKeyframe(b, InterpolationType.LINEAR));

        // Before first keyframe -> clamped to first
        KeyframeChange before = track.createKeyframeChange(0f, null);
        assertInstanceOf(KeyframeChangeLight.class, before);
        assertEquals(0.0, ((KeyframeChangeLight) before).data().x, 1e-5);
        assertEquals(2.0f, ((KeyframeChangeLight) before).data().intensity, 1e-5f);

        // Midpoint -> linear pos/intensity/color + spherical direction halfway between +X and +Z
        KeyframeChange mid = track.createKeyframeChange(20f, null);
        assertInstanceOf(KeyframeChangeLight.class, mid);
        LightKeyframeData md = ((KeyframeChangeLight) mid).data();
        assertEquals(5.0, md.x, 1e-5);
        assertEquals(0.5f, md.r, 1e-5f);
        assertEquals(5.0f, md.intensity, 1e-5f);
        assertEquals(3.25f, md.cookieRotation, 1e-5f);
        float invSqrt2 = (float) (1.0 / Math.sqrt(2.0));
        assertEquals(invSqrt2, md.dirX, 1e-4f);
        assertEquals(0.0f, md.dirY, 1e-4f);
        assertEquals(invSqrt2, md.dirZ, 1e-4f);

        // After last keyframe -> clamped to last
        KeyframeChange after = track.createKeyframeChange(100f, null);
        assertInstanceOf(KeyframeChangeLight.class, after);
        assertEquals(10.0, ((KeyframeChangeLight) after).data().x, 1e-5);
        assertEquals(8.0f, ((KeyframeChangeLight) after).data().intensity, 1e-5f);
    }

    @Test
    void slerpHandlesAntipodalDirectionsWithoutZeroVector() {
        float[] mid = LightKeyframeData.slerpDir(0f, 1f, 0f, 0f, -1f, 0f, 0.5f);
        float len = (float) Math.sqrt(mid[0] * mid[0] + mid[1] * mid[1] + mid[2] * mid[2]);
        assertEquals(1.0f, len, 1e-4f);
    }

    @Test
    void smoothAndHermiteInterpolationProduceValidLights() {
        KeyframeTrack track = new KeyframeTrack(LightKeyframeType.INSTANCE);
        track.keyframesByTick.put(0, new LightKeyframe(sampleSpot("s", 0, 0f, 1f, 1f, 0f, 0f), InterpolationType.SMOOTH));
        track.keyframesByTick.put(20, new LightKeyframe(sampleSpot("s", 10, 0.5f, 4f, 0f, -1f, 0f), InterpolationType.SMOOTH));
        track.keyframesByTick.put(40, new LightKeyframe(sampleSpot("s", 20, 1f, 9f, 0f, 0f, 1f), InterpolationType.SMOOTH));

        KeyframeChange smooth = track.createKeyframeChange(15f, null);
        assertInstanceOf(KeyframeChangeLight.class, smooth);
        LightKeyframeData sd = ((KeyframeChangeLight) smooth).data();
        float dirLen = (float) Math.sqrt(sd.dirX * sd.dirX + sd.dirY * sd.dirY + sd.dirZ * sd.dirZ);
        assertEquals(1f, dirLen, 1e-4f);
        assertTrue(sd.intensity >= 0f);

        KeyframeTrack hermiteTrack = new KeyframeTrack(LightKeyframeType.INSTANCE);
        hermiteTrack.keyframesByTick.put(0, new LightKeyframe(sampleSpot("h", 0, 0f, 1f, 1f, 0f, 0f), InterpolationType.HERMITE));
        hermiteTrack.keyframesByTick.put(20, new LightKeyframe(sampleSpot("h", 10, 0.5f, 4f, 0f, -1f, 0f), InterpolationType.HERMITE));
        hermiteTrack.keyframesByTick.put(40, new LightKeyframe(sampleSpot("h", 20, 1f, 9f, 0f, 0f, 1f), InterpolationType.HERMITE));

        KeyframeChange hermite = hermiteTrack.createKeyframeChange(10f, null);
        assertInstanceOf(KeyframeChangeLight.class, hermite);
        assertTrue(((KeyframeChangeLight) hermite).data().x > 0.0);
    }

    @Test
    void globalLightSettingsGsonAndInterpolationRoundTrip() {
        GlobalLightSettingsData g1 = new GlobalLightSettingsData();
        g1.vlIntensity = 1.0f;
        g1.vlSteps = 24;
        g1.shadowSoftness = 0.1f;
        g1.outlineStrength = 0.5f;
        g1.autoLightIntensity = 1.0f;

        GlobalLightSettingsData g2 = g1.copy();
        g2.vlIntensity = 3.0f;
        g2.vlSteps = 48;
        g2.shadowSoftness = 0.5f;
        g2.outlineStrength = 2.5f;
        g2.autoLightIntensity = 3.0f;

        LightGlobalsKeyframe kf = new LightGlobalsKeyframe(g1, InterpolationType.LINEAR);
        String json = FlashbackGson.COMPRESSED.toJson(kf, Keyframe.class);
        Keyframe restored = FlashbackGson.COMPRESSED.fromJson(json, Keyframe.class);
        assertInstanceOf(LightGlobalsKeyframe.class, restored);
        assertEquals(1.0f, ((LightGlobalsKeyframe) restored).data.vlIntensity, 1e-5f);
        assertEquals(24, ((LightGlobalsKeyframe) restored).data.vlSteps);

        KeyframeTrack track = new KeyframeTrack(LightGlobalsKeyframeType.INSTANCE);
        track.keyframesByTick.put(0, new LightGlobalsKeyframe(g1, InterpolationType.LINEAR));
        track.keyframesByTick.put(20, new LightGlobalsKeyframe(g2, InterpolationType.LINEAR));

        KeyframeChange mid = track.createKeyframeChange(10f, null);
        assertInstanceOf(KeyframeChangeLightGlobals.class, mid);
        GlobalLightSettingsData md = ((KeyframeChangeLightGlobals) mid).data();
        assertEquals(2.0f, md.vlIntensity, 1e-5f);
        assertEquals(36, md.vlSteps);
        assertEquals(0.3f, md.shadowSoftness, 1e-5f);
        assertEquals(1.5f, md.outlineStrength, 1e-5f);
        assertEquals(2.0f, md.autoLightIntensity, 1e-5f);

        // Pack/unpack round-trip
        GlobalLightSettingsData unpacked = GlobalLightSettingsData.unpack(md.packFloats(), md.packInts(), md.packFlags());
        assertEquals(md.vlIntensity, unpacked.vlIntensity, 1e-5f);
        assertEquals(md.vlSteps, unpacked.vlSteps);
        assertEquals(md.outlineStrength, unpacked.outlineStrength, 1e-5f);
        assertEquals(md.autoLights, unpacked.autoLights);
    }

    @Test
    void multipleLightTracksApplyIndependently() {
        Map<String, LightKeyframeData> applied = new HashMap<>();
        final GlobalLightSettingsData[] appliedGlobals = new GlobalLightSettingsData[1];

        KeyframeHandler handler = new KeyframeHandler() {
            @Override
            public boolean supportsKeyframeChange(Class<? extends KeyframeChange> clazz) {
                return clazz == KeyframeChangeLight.class || clazz == KeyframeChangeLightGlobals.class;
            }

            @Override
            public void applyLight(LightKeyframeData data) {
                applied.put(data.uid, data);
            }

            @Override
            public void applyLightGlobals(GlobalLightSettingsData data) {
                appliedGlobals[0] = data;
            }
        };

        KeyframeTrack t1 = new KeyframeTrack(LightKeyframeType.INSTANCE);
        t1.targetLightUid = "A";
        t1.keyframesByTick.put(0, new LightKeyframe(sampleSpot("A", 1, 1f, 2f, 0f, -1f, 0f), InterpolationType.LINEAR));
        t1.keyframesByTick.put(20, new LightKeyframe(sampleSpot("A", 5, 1f, 6f, 0f, -1f, 0f), InterpolationType.LINEAR));

        KeyframeTrack t2 = new KeyframeTrack(LightKeyframeType.INSTANCE);
        t2.targetLightUid = "B";
        t2.keyframesByTick.put(10, new LightKeyframe(sampleSpot("B", 10, 0f, 4f, 0f, -1f, 0f), InterpolationType.LINEAR));
        t2.keyframesByTick.put(30, new LightKeyframe(sampleSpot("B", 20, 0f, 8f, 0f, -1f, 0f), InterpolationType.LINEAR));

        KeyframeChange c1 = t1.createKeyframeChange(10f, null);
        KeyframeChange c2 = t2.createKeyframeChange(10f, null);
        assertNotNull(c1);
        assertNotNull(c2);
        c1.apply(handler);
        c2.apply(handler);

        assertEquals(2, applied.size());
        assertEquals(3.0, applied.get("A").x, 1e-5);
        assertEquals(10.0, applied.get("B").x, 1e-5);
        assertTrue(LightKeyframeType.INSTANCE.allowApplyingDuplicateKeyframeChanges());
    }
}
