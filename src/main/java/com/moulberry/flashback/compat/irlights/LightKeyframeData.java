package com.moulberry.flashback.compat.irlights;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.moulberry.flashback.Interpolation;

import java.lang.reflect.Type;
import java.util.UUID;

/**
 * Pure-Java snapshot of every property on an IRL-editor {@code PlacedLight}.
 * Used for Flashback keyframes, replay persistence ({@code EditorState.baseLights}),
 * and zero-compile-dependency data transfer to/from {@code irl-redactor}.
 */
public class LightKeyframeData {

    // Bitmask flags for packed transfer
    public static final int FLAG_IS_SPOT       = 1 << 0;
    public static final int FLAG_ENABLED       = 1 << 1;
    public static final int FLAG_SHADOWS       = 1 << 2;
    public static final int FLAG_ENTITIES_ONLY = 1 << 3;
    public static final int FLAG_BLOCKS_ONLY   = 1 << 4;
    public static final int FLAG_COOKIE_INVERT = 1 << 5;

    public static final int FLOAT_COUNT = 18;

    public String uid;
    public String name;
    public boolean isSpot;
    public boolean enabled = true;

    public double x, y, z;
    public float dirX = 0f, dirY = -1f, dirZ = 0f;

    public float r = 1f, g = 1f, b = 1f, a = 1f;
    public float intensity = 1f;
    public float radius = 6f;
    public float range = 12f;
    public float outerAngleDeg = 35f;
    public float innerAngleDeg = 25f;
    public float beamStrength = 1f;
    public float anisotropy = 0.4f;
    public float vlDensity = 0.05f;
    public float bulbSize = 0f;

    public boolean entitiesOnly = false;
    public boolean blocksOnly = false;
    public boolean shadows = true;

    public String cookie = "";
    public float cookieRotation = 0f;
    public float cookieScale = 1f;
    public boolean cookieInvert = false;

    public LightKeyframeData() {
        this.uid = UUID.randomUUID().toString();
        this.name = "Light";
    }

    public LightKeyframeData copy() {
        LightKeyframeData d = new LightKeyframeData();
        d.uid = this.uid;
        d.name = this.name;
        d.isSpot = this.isSpot;
        d.enabled = this.enabled;
        d.x = this.x;
        d.y = this.y;
        d.z = this.z;
        d.dirX = this.dirX;
        d.dirY = this.dirY;
        d.dirZ = this.dirZ;
        d.r = this.r;
        d.g = this.g;
        d.b = this.b;
        d.a = this.a;
        d.intensity = this.intensity;
        d.radius = this.radius;
        d.range = this.range;
        d.outerAngleDeg = this.outerAngleDeg;
        d.innerAngleDeg = this.innerAngleDeg;
        d.beamStrength = this.beamStrength;
        d.anisotropy = this.anisotropy;
        d.vlDensity = this.vlDensity;
        d.bulbSize = this.bulbSize;
        d.entitiesOnly = this.entitiesOnly;
        d.blocksOnly = this.blocksOnly;
        d.shadows = this.shadows;
        d.cookie = this.cookie != null ? this.cookie : "";
        d.cookieRotation = this.cookieRotation;
        d.cookieScale = this.cookieScale;
        d.cookieInvert = this.cookieInvert;
        return d;
    }

    public double[] packPos() {
        return new double[]{ this.x, this.y, this.z };
    }

    public float[] packFloats() {
        return new float[]{
            this.dirX, this.dirY, this.dirZ,
            this.r, this.g, this.b, this.a,
            this.intensity, this.radius, this.range,
            this.outerAngleDeg, this.innerAngleDeg,
            this.beamStrength, this.anisotropy, this.vlDensity,
            this.bulbSize, this.cookieRotation, this.cookieScale
        };
    }

    public int packFlags() {
        int flags = 0;
        if (this.isSpot) flags |= FLAG_IS_SPOT;
        if (this.enabled) flags |= FLAG_ENABLED;
        if (this.shadows) flags |= FLAG_SHADOWS;
        if (this.entitiesOnly) flags |= FLAG_ENTITIES_ONLY;
        if (this.blocksOnly) flags |= FLAG_BLOCKS_ONLY;
        if (this.cookieInvert) flags |= FLAG_COOKIE_INVERT;
        return flags;
    }

    public Object[] packTuple() {
        return new Object[]{
            this.uid != null ? this.uid : UUID.randomUUID().toString(),
            this.name != null ? this.name : "Light",
            this.cookie != null ? this.cookie : "",
            packPos(),
            packFloats(),
            packFlags()
        };
    }

    public static LightKeyframeData unpack(String uid, String name, String cookie, double[] pos, float[] floats, int flags) {
        LightKeyframeData d = new LightKeyframeData();
        d.uid = (uid != null && !uid.isEmpty()) ? uid : UUID.randomUUID().toString();
        d.name = (name != null) ? name : "Light";
        d.cookie = (cookie != null) ? cookie : "";
        if (pos != null && pos.length >= 3) {
            d.x = pos[0];
            d.y = pos[1];
            d.z = pos[2];
        }
        if (floats != null && floats.length >= 18) {
            d.dirX = floats[0];
            d.dirY = floats[1];
            d.dirZ = floats[2];
            d.r = floats[3];
            d.g = floats[4];
            d.b = floats[5];
            d.a = floats[6];
            d.intensity = floats[7];
            d.radius = floats[8];
            d.range = floats[9];
            d.outerAngleDeg = floats[10];
            d.innerAngleDeg = floats[11];
            d.beamStrength = floats[12];
            d.anisotropy = floats[13];
            d.vlDensity = floats[14];
            d.bulbSize = floats[15];
            d.cookieRotation = floats[16];
            d.cookieScale = floats[17];
        }
        d.isSpot = (flags & FLAG_IS_SPOT) != 0;
        d.enabled = (flags & FLAG_ENABLED) != 0;
        d.shadows = (flags & FLAG_SHADOWS) != 0;
        d.entitiesOnly = (flags & FLAG_ENTITIES_ONLY) != 0;
        d.blocksOnly = (flags & FLAG_BLOCKS_ONLY) != 0;
        d.cookieInvert = (flags & FLAG_COOKIE_INVERT) != 0;
        d.sanitize();
        return d;
    }

    public static LightKeyframeData unpackTuple(Object[] tuple) {
        if (tuple == null || tuple.length < 6) {
            return null;
        }
        return unpack(
            (String) tuple[0],
            (String) tuple[1],
            (String) tuple[2],
            (double[]) tuple[3],
            (float[]) tuple[4],
            (Integer) tuple[5]
        );
    }

    public void sanitize() {
        float len = (float) Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        if (len > 1e-5f) {
            dirX /= len;
            dirY /= len;
            dirZ /= len;
        } else {
            dirX = 0f;
            dirY = -1f;
            dirZ = 0f;
        }
        r = clamp(r, 0f, 1f);
        g = clamp(g, 0f, 1f);
        b = clamp(b, 0f, 1f);
        a = clamp(a, 0f, 1f);
        intensity = Math.max(0f, intensity);
        radius = Math.max(0.1f, radius);
        range = Math.max(0.1f, range);
        outerAngleDeg = clamp(outerAngleDeg, 1f, 179f);
        innerAngleDeg = clamp(innerAngleDeg, 0f, outerAngleDeg);
        beamStrength = Math.max(0f, beamStrength);
        anisotropy = clamp(anisotropy, -0.95f, 0.95f);
        vlDensity = clamp(vlDensity, 0.001f, 1.0f);
        bulbSize = clamp(bulbSize, 0f, 2f);
        cookieScale = Math.max(0.05f, cookieScale);
        if (cookie == null) {
            cookie = "";
        }
        if (name == null) {
            name = "Light";
        }
        if (uid == null || uid.isEmpty()) {
            uid = UUID.randomUUID().toString();
        }
    }

    /**
     * Interpolates linearly between {@code from} and {@code to} using spherical
     * interpolation for the spotlight direction and step-hold for discrete flags.
     */
    public static LightKeyframeData lerp(LightKeyframeData from, LightKeyframeData to, double amount) {
        LightKeyframeData out = from.copy();
        float f = (float) amount;

        out.x = Interpolation.linear(from.x, to.x, amount);
        out.y = Interpolation.linear(from.y, to.y, amount);
        out.z = Interpolation.linear(from.z, to.z, amount);

        float[] dir = slerpDir(from.dirX, from.dirY, from.dirZ, to.dirX, to.dirY, to.dirZ, f);
        out.dirX = dir[0];
        out.dirY = dir[1];
        out.dirZ = dir[2];

        out.r = Interpolation.linear(from.r, to.r, f);
        out.g = Interpolation.linear(from.g, to.g, f);
        out.b = Interpolation.linear(from.b, to.b, f);
        out.a = Interpolation.linear(from.a, to.a, f);
        out.intensity = Interpolation.linear(from.intensity, to.intensity, f);
        out.radius = Interpolation.linear(from.radius, to.radius, f);
        out.range = Interpolation.linear(from.range, to.range, f);
        out.outerAngleDeg = Interpolation.linear(from.outerAngleDeg, to.outerAngleDeg, f);
        out.innerAngleDeg = Interpolation.linear(from.innerAngleDeg, to.innerAngleDeg, f);
        out.beamStrength = Interpolation.linear(from.beamStrength, to.beamStrength, f);
        out.anisotropy = Interpolation.linear(from.anisotropy, to.anisotropy, f);
        out.vlDensity = Interpolation.linear(from.vlDensity, to.vlDensity, f);
        out.bulbSize = Interpolation.linear(from.bulbSize, to.bulbSize, f);
        out.cookieRotation = Interpolation.linear(from.cookieRotation, to.cookieRotation, f);
        out.cookieScale = Interpolation.linear(from.cookieScale, to.cookieScale, f);

        // Discrete fields hold the starting keyframe until t >= 1.0
        LightKeyframeData discrete = amount >= 1.0 ? to : from;
        out.isSpot = discrete.isSpot;
        out.enabled = discrete.enabled;
        out.shadows = discrete.shadows;
        out.entitiesOnly = discrete.entitiesOnly;
        out.blocksOnly = discrete.blocksOnly;
        out.cookie = discrete.cookie;
        out.cookieInvert = discrete.cookieInvert;
        out.uid = from.uid != null ? from.uid : to.uid;
        out.name = from.name != null ? from.name : to.name;

        out.sanitize();
        return out;
    }

    /** Spherical linear interpolation between two 3D direction vectors. */
    public static float[] slerpDir(float ax, float ay, float az, float bx, float by, float bz, float t) {
        float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        if (al > 1e-5f) { ax /= al; ay /= al; az /= al; } else { ax = 0f; ay = -1f; az = 0f; }

        float bl = (float) Math.sqrt(bx * bx + by * by + bz * bz);
        if (bl > 1e-5f) { bx /= bl; by /= bl; bz /= bl; } else { bx = 0f; by = -1f; bz = 0f; }

        float dot = clamp(ax * bx + ay * by + az * bz, -1f, 1f);
        if (dot > 0.9995f) {
            return normalize(ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t);
        }
        if (dot < -0.9995f) {
            // Antipodal: pick an arbitrary orthogonal axis and rotate by pi * t
            float px, py, pz;
            if (Math.abs(ay) < 0.9f) {
                px = -az; py = 0f; pz = ax;
            } else {
                px = 1f; py = 0f; pz = 0f;
            }
            float[] ortho = normalize(px, py, pz);
            double angle = Math.PI * t;
            float c = (float) Math.cos(angle);
            float s = (float) Math.sin(angle);
            return normalize(ax * c + ortho[0] * s, ay * c + ortho[1] * s, az * c + ortho[2] * s);
        }

        double theta = Math.acos(dot);
        double sinTheta = Math.sin(theta);
        float w0 = (float) (Math.sin((1.0 - t) * theta) / sinTheta);
        float w1 = (float) (Math.sin(t * theta) / sinTheta);
        return normalize(ax * w0 + bx * w1, ay * w0 + by * w1, az * w0 + bz * w1);
    }

    public static float[] normalize(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l > 1e-5f) {
            return new float[]{ x / l, y / l, z / l };
        }
        return new float[]{ 0f, -1f, 0f };
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    public static int rgbToAbgr(float r, float g, float b) {
        int ri = (int) (clamp(r, 0f, 1f) * 255f) & 0xFF;
        int gi = (int) (clamp(g, 0f, 1f) * 255f) & 0xFF;
        int bi = (int) (clamp(b, 0f, 1f) * 255f) & 0xFF;
        return 0xFF000000 | (bi << 16) | (gi << 8) | ri;
    }

    public static class TypeAdapter implements JsonSerializer<LightKeyframeData>, JsonDeserializer<LightKeyframeData> {
        @Override
        public LightKeyframeData deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject o = json.getAsJsonObject();
            LightKeyframeData d = new LightKeyframeData();
            if (o.has("uid")) d.uid = o.get("uid").getAsString();
            if (o.has("name")) d.name = o.get("name").getAsString();
            if (o.has("isSpot")) d.isSpot = o.get("isSpot").getAsBoolean();
            if (o.has("enabled")) d.enabled = o.get("enabled").getAsBoolean();
            if (o.has("x")) d.x = o.get("x").getAsDouble();
            if (o.has("y")) d.y = o.get("y").getAsDouble();
            if (o.has("z")) d.z = o.get("z").getAsDouble();
            if (o.has("dirX")) d.dirX = o.get("dirX").getAsFloat();
            if (o.has("dirY")) d.dirY = o.get("dirY").getAsFloat();
            if (o.has("dirZ")) d.dirZ = o.get("dirZ").getAsFloat();
            if (o.has("r")) d.r = o.get("r").getAsFloat();
            if (o.has("g")) d.g = o.get("g").getAsFloat();
            if (o.has("b")) d.b = o.get("b").getAsFloat();
            if (o.has("a")) d.a = o.get("a").getAsFloat();
            if (o.has("intensity")) d.intensity = o.get("intensity").getAsFloat();
            if (o.has("radius")) d.radius = o.get("radius").getAsFloat();
            if (o.has("range")) d.range = o.get("range").getAsFloat();
            if (o.has("outerAngleDeg")) d.outerAngleDeg = o.get("outerAngleDeg").getAsFloat();
            if (o.has("innerAngleDeg")) d.innerAngleDeg = o.get("innerAngleDeg").getAsFloat();
            if (o.has("beamStrength")) d.beamStrength = o.get("beamStrength").getAsFloat();
            if (o.has("anisotropy")) d.anisotropy = o.get("anisotropy").getAsFloat();
            if (o.has("vlDensity")) d.vlDensity = o.get("vlDensity").getAsFloat();
            if (o.has("bulbSize")) d.bulbSize = o.get("bulbSize").getAsFloat();
            if (o.has("entitiesOnly")) d.entitiesOnly = o.get("entitiesOnly").getAsBoolean();
            if (o.has("blocksOnly")) d.blocksOnly = o.get("blocksOnly").getAsBoolean();
            if (o.has("shadows")) d.shadows = o.get("shadows").getAsBoolean();
            if (o.has("cookie")) d.cookie = o.get("cookie").getAsString();
            if (o.has("cookieRotation")) d.cookieRotation = o.get("cookieRotation").getAsFloat();
            if (o.has("cookieScale")) d.cookieScale = o.get("cookieScale").getAsFloat();
            if (o.has("cookieInvert")) d.cookieInvert = o.get("cookieInvert").getAsBoolean();
            d.sanitize();
            return d;
        }

        @Override
        public JsonElement serialize(LightKeyframeData src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject o = new JsonObject();
            o.addProperty("uid", src.uid);
            o.addProperty("name", src.name);
            o.addProperty("isSpot", src.isSpot);
            o.addProperty("enabled", src.enabled);
            o.addProperty("x", src.x);
            o.addProperty("y", src.y);
            o.addProperty("z", src.z);
            o.addProperty("dirX", src.dirX);
            o.addProperty("dirY", src.dirY);
            o.addProperty("dirZ", src.dirZ);
            o.addProperty("r", src.r);
            o.addProperty("g", src.g);
            o.addProperty("b", src.b);
            o.addProperty("a", src.a);
            o.addProperty("intensity", src.intensity);
            o.addProperty("radius", src.radius);
            o.addProperty("range", src.range);
            o.addProperty("outerAngleDeg", src.outerAngleDeg);
            o.addProperty("innerAngleDeg", src.innerAngleDeg);
            o.addProperty("beamStrength", src.beamStrength);
            o.addProperty("anisotropy", src.anisotropy);
            o.addProperty("vlDensity", src.vlDensity);
            o.addProperty("bulbSize", src.bulbSize);
            o.addProperty("entitiesOnly", src.entitiesOnly);
            o.addProperty("blocksOnly", src.blocksOnly);
            o.addProperty("shadows", src.shadows);
            o.addProperty("cookie", src.cookie != null ? src.cookie : "");
            o.addProperty("cookieRotation", src.cookieRotation);
            o.addProperty("cookieScale", src.cookieScale);
            o.addProperty("cookieInvert", src.cookieInvert);
            return o;
        }
    }
}
