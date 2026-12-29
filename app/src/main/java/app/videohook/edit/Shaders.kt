package app.videohook.edit

/** The programs that the phone's graphics chip runs for every frame. Places run from 0 to 1, from the bottom left. */
internal object Shaders {
    const val POINTS = """
attribute vec4 aFramePosition;
varying vec2 vAt;
void main() {
  gl_Position = aFramePosition;
  vAt = aFramePosition.xy * 0.5 + 0.5;
}"""

    private const val PRECISION = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vAt;
"""

    /** Fills a small picture with the middle of the clip, and blurs it along [uStep][SOFTEN]. */
    const val SOFTEN = PRECISION + """
uniform sampler2D uFrame;
uniform vec2 uPart;
uniform vec2 uStep;
void main() {
  vec2 at = (vAt - 0.5) * uPart + 0.5;
  vec3 sum = texture2D(uFrame, at).rgb * 0.196;
  sum += (texture2D(uFrame, at + uStep * 1.41).rgb + texture2D(uFrame, at - uStep * 1.41).rgb) * 0.297;
  sum += (texture2D(uFrame, at + uStep * 3.29).rgb + texture2D(uFrame, at - uStep * 3.29).rgb) * 0.105;
  gl_FragColor = vec4(sum, 1.0);
}"""

    /** Draws what is laid over the video. The pictures come with their transparency already in their colors. */
    const val LAY_POINTS = """
attribute vec4 aFramePosition;
uniform vec4 uPlace;
uniform vec2 uTurn;
uniform float uRatio;
varying vec2 vAt;
void main() {
  vec2 at = aFramePosition.xy * uPlace.zw * vec2(uRatio, 1.0);
  at = vec2(at.x * uTurn.x + at.y * uTurn.y, at.y * uTurn.x - at.x * uTurn.y) / vec2(uRatio, 1.0);
  gl_Position = vec4(uPlace.xy + at, 0.0, 1.0);
  vAt = vec2(aFramePosition.x * 0.5 + 0.5, 0.5 - aFramePosition.y * 0.5);
}"""

    const val LAY = PRECISION + """
uniform sampler2D uPicture;
uniform float uAlpha;
uniform vec2 uShown;
void main() {
  float far = uShown.y > 0.5 ? 1.0 - vAt.x : vAt.x;
  gl_FragColor = texture2D(uPicture, vAt) * uAlpha * (1.0 - smoothstep(uShown.x - 0.1, uShown.x, far));
}"""

    /** Turns and cuts a picture, and changes its colors. [Dress] says how. */
    const val DRESS = PRECISION + """
uniform sampler2D uFrame;
uniform vec2 uFrom;
uniform vec4 uAcross;
uniform mat4 uColors;
uniform vec3 uBase;
void main() {
  vec3 color = texture2D(uFrame, uFrom + uAcross.xy * vAt.x + uAcross.zw * vAt.y).rgb;
  gl_FragColor = vec4(clamp((uColors * vec4(color, 1.0)).rgb + uBase, 0.0, 1.0), 1.0);
}"""

    /** Takes a picture right from a decoder, the right way up. */
    const val COPY = "#extension GL_OES_EGL_image_external : require\n" + PRECISION + """
uniform samplerExternalOES uPicture;
uniform mat4 uPlaced;
void main() {
  gl_FragColor = vec4(texture2D(uPicture, (uPlaced * vec4(vAt, 0.0, 1.0)).xy).rgb, 1.0);
}"""

    /** Makes a picture small enough to look for people in it. Its first row is the top one. */
    const val SHRINK = PRECISION + """
uniform sampler2D uPicture;
uniform float uFlipped;
uniform vec2 uFrom;
uniform vec4 uAcross;
void main() {
  vec3 sum = vec3(0.0);
  for (int y = 0; y < 4; y++) {
    for (int x = 0; x < 4; x++) {
      vec2 up = vec2(vAt.x, 1.0 - vAt.y) + (vec2(float(x), float(y)) - 1.5) / 1024.0;
      vec2 at = uFrom + uAcross.xy * up.x + uAcross.zw * up.y;
      sum += texture2D(uPicture, vec2(at.x, mix(at.y, 1.0 - at.y, uFlipped))).rgb;
    }
  }
  gl_FragColor = vec4(sum / 16.0, 1.0);
}"""

    /** Draws a layer: like [LAY], with an outline, and without the color that is not wanted. */
    const val LAYER = PRECISION + """
uniform sampler2D uPicture;
uniform float uFlipped;
uniform vec2 uFrom;
uniform vec4 uAcross;
uniform mat4 uColors;
uniform vec3 uBase;
uniform float uAlpha;
uniform vec3 uCut;
uniform vec4 uScreen;
uniform float uSoft;

#ifdef PERSON
uniform sampler2D uMask;

/** How much of a person is here. The mask is small, so the points in it that have the same color as this one count the most. */
float person(vec3 color) {
  float rough = texture2D(uMask, vAt).a;
  if (rough < 0.02 || rough > 0.98) return rough;
  vec2 at = vAt * 256.0 - 0.5;
  vec2 sum = vec2(0.0);
  for (int y = -1; y < 3; y++) {
    for (int x = -1; x < 3; x++) {
      vec2 point = floor(at) + vec2(float(x), float(y));
      vec4 small = texture2D(uMask, (point + 0.5) / 256.0);
      vec2 away = point - at;
      vec3 unlike = small.rgb - color;
      float near = max(1.0 - dot(away, away) / 4.0, 0.0);
      sum += vec2(small.a, 1.0) * near * (near * exp(-60.0 * dot(unlike, unlike)) + 0.0001);
    }
  }
  return sum.x / sum.y;
}
#endif

vec2 dye(vec3 color) { return vec2(-0.169 * color.r - 0.331 * color.g + 0.5 * color.b, 0.5 * color.r - 0.419 * color.g - 0.081 * color.b); }

void main() {
  vec2 from_edge = abs(vAt - 0.5) * uCut.xy - uCut.xy * 0.5 + uCut.z;
  float outside = length(max(from_edge, 0.0)) + min(max(from_edge.x, from_edge.y), 0.0) - uCut.z;
  float seen = uCut.z > 0.0 ? 1.0 - smoothstep(-0.006, 0.0, outside) : 1.0;
  vec2 up = vec2(vAt.x, 1.0 - vAt.y);
  vec2 at = uFrom + uAcross.xy * up.x + uAcross.zw * up.y;
  vec4 color = texture2D(uPicture, vec2(at.x, mix(at.y, 1.0 - at.y, uFlipped)));
  if (uScreen.a > 0.0) {
    vec2 own = dye(uScreen.rgb);
    float far = distance(dye(color.rgb), own);
    float kept = smoothstep(uScreen.a, uScreen.a + uSoft, far);
    // What shines back from the screen onto someone goes too.
    float most = max(uScreen.r, max(uScreen.g, uScreen.b));
    vec3 main = step(vec3(most), uScreen.rgb);
    float other = max(max(color.r * (1.0 - main.r), color.g * (1.0 - main.g)), color.b * (1.0 - main.b));
    color.rgb = mix(color.rgb, min(color.rgb, vec3(other)), main);
    color *= kept;
  }
#ifdef PERSON
  // It begins late, so that nothing of the background shines around someone.
  color *= smoothstep(0.4, 0.8, person(color.rgb));
#endif
  color.rgb = clamp((uColors * vec4(color.rgb, 1.0)).rgb + uBase * color.a, 0.0, 1.0);
  gl_FragColor = color * uAlpha * seen;
}"""

    /** A [LAYER] of which only the people are seen, as [PersonMask] found them. */
    const val PERSON = "#define PERSON\n" + LAYER

    /** Many small pictures at once, whose corners are already where they belong. */
    const val SWARM_POINTS = """
attribute vec4 aCorner;
attribute float aAlpha;
varying vec2 vAt;
varying float vAlpha;
void main() {
  gl_Position = vec4(aCorner.xy, 0.0, 1.0);
  vAt = aCorner.zw;
  vAlpha = aAlpha;
}"""

    const val SWARM = PRECISION + """
uniform sampler2D uPicture;
varying float vAlpha;
void main() {
  gl_FragColor = texture2D(uPicture, vAt) * vAlpha;
}"""

    /**
     * The clip in its window with its colors, and the change from the last picture of the clip before. There is
     * one program for each [cut] and [effect], since phones are slow with one that knows all of them.
     */
    fun scene(cut: Cut, effect: Effect): String = PRECISION + INPUTS + HELPERS + (tricks[effect] ?: Trick()).code + PICTURE + CHANGES + "vec3 changing(vec2 at) {\n  float t = uDone;\n${changes[cut] ?: "return now(at);"}\n}\n" + """
void main() {
  vec3 color = changing(vAt);
  color *= 1.0 - uDust.x * uStrength * smoothstep(0.3, 0.78, length(vAt - 0.5));
  color += (noise(vAt * 731.0 + fract(uTime * 7.13)) - 0.5) * uDust.y * 0.22;
  color -= uDust.z * uStrength * 0.05 * step(0.5, fract(vAt.y * 180.0));
  gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}"""

    private const val INPUTS = """
uniform sampler2D uFrame;
uniform sampler2D uSoft;
uniform sampler2D uKept;
uniform float uHasKept;
uniform float uRatio;
uniform float uPictureRatio;
uniform vec4 uWindow;
uniform float uRound;
uniform float uWhole;
uniform float uFocus;
uniform float uOnlySoft;
uniform vec4 uBack;
uniform vec4 uMove;
uniform vec2 uLean;
uniform float uLight;
uniform float uDone;
uniform float uTime;
uniform float uSince;
uniform float uGone;
uniform float uBeat;
uniform vec3 uTint;
uniform vec3 uGain;
uniform vec3 uShadows;
uniform vec3 uLights;
uniform vec4 uTone;
uniform vec4 uDust;
uniform float uStrength;
"""

    private const val HELPERS = """
float ratio;
float loose;

float noise(vec2 at) { return fract(sin(dot(at, vec2(12.9898, 78.233))) * 43758.5453); }

float even(vec2 at) {
  vec2 cell = floor(at);
  vec2 in_cell = fract(at);
  in_cell = in_cell * in_cell * (3.0 - 2.0 * in_cell);
  return mix(mix(noise(cell), noise(cell + vec2(1.0, 0.0)), in_cell.x), mix(noise(cell + vec2(0.0, 1.0)), noise(cell + vec2(1.0, 1.0)), in_cell.x), in_cell.y);
}

float clouds(vec2 at) { return even(at) * 0.55 + even(at * 2.1 + 7.3) * 0.28 + even(at * 4.3 + 3.1) * 0.17; }

float light(vec3 color) { return dot(color, vec3(0.299, 0.587, 0.114)); }

vec2 mirrored(vec2 at) { return 1.0 - abs(mod(at, 2.0) - 1.0); }

float eased(float t) { return t < 0.5 ? 4.0 * t * t * t : 1.0 - pow(-2.0 * t + 2.0, 3.0) * 0.5; }

vec3 toned(vec3 color, vec3 glow) {
  vec3 to = color * uGain;
  to = 1.0 - (1.0 - to) * (1.0 - glow * glow * uTone.w);
  to = (to - 0.5) * uTone.x + 0.5;
  float bright = clamp(light(to), 0.0, 1.0);
  to = mix(vec3(bright), to, uTone.y);
  to += uShadows * (1.0 - bright) * (1.0 - bright) + uLights * bright * bright;
  to = to * (1.0 - uTone.z) + uTone.z;
  return mix(color, clamp(to, 0.0, 1.0), uStrength);
}

vec3 soft(vec2 at) { return texture2D(uSoft, at).rgb; }

vec3 softened(vec2 uv) {
  vec2 part = uPictureRatio > uRatio ? vec2(uRatio / uPictureRatio, 1.0) : vec2(1.0, uPictureRatio / uRatio);
  return texture2D(uSoft, clamp((uv - 0.5) / part + 0.5, 0.0, 1.0)).rgb;
}

vec3 picture(vec2 at) {
  float shaken = uDust.z * uStrength;
  if (shaken <= 0.0) return texture2D(uFrame, at).rgb;
  at.x += (noise(vec2(floor(at.y * 240.0), floor(uTime * 24.0))) - 0.5) * 0.003 * shaken;
  at.x += step(0.985, noise(vec2(floor(at.y * 26.0), floor(uTime * 9.0)))) * 0.02 * shaken;
  return vec3(texture2D(uFrame, at + vec2(0.004 * shaken, 0.0)).r, texture2D(uFrame, at).g, texture2D(uFrame, at - vec2(0.004 * shaken, 0.0)).b);
}

float outline(vec2 uv) {
  vec2 px = vec2(1.0 / uPictureRatio, 1.0) * 0.0017;
  float a = light(texture2D(uFrame, uv + px * vec2(-1.0, 1.0)).rgb);
  float b = light(texture2D(uFrame, uv + px * vec2(0.0, 1.0)).rgb);
  float c = light(texture2D(uFrame, uv + px).rgb);
  float d = light(texture2D(uFrame, uv + px * vec2(-1.0, 0.0)).rgb);
  float e = light(texture2D(uFrame, uv + px * vec2(1.0, 0.0)).rgb);
  float f = light(texture2D(uFrame, uv - px).rgb);
  float g = light(texture2D(uFrame, uv - px * vec2(0.0, 1.0)).rgb);
  float h = light(texture2D(uFrame, uv + px * vec2(1.0, -1.0)).rgb);
  return length(vec2(c + 2.0 * e + h - a - 2.0 * d - f, a + 2.0 * b + c - f - 2.0 * g - h));
}
"""

    /** The clip as it is now. [Trick]s come in where the place in the window is found, where the picture is read, and at the end. */
    private const val PICTURE = """
vec3 now(vec2 at) {
  vec3 behind = mix(toned(soft(at), soft(at)) * 0.6, uBack.rgb, uBack.a);
  if (uOnlySoft > 0.5) return behind;
  vec2 size = uWindow.zw - uWindow.xy;
  vec2 in_window = (at - uWindow.xy) / size - 0.5;
  ratio = uRatio * size.x / size.y;
  vec2 from_edge = abs(in_window * vec2(ratio, 1.0)) - vec2(ratio, 1.0) * 0.5 + uRound;
  float outside = length(max(from_edge, 0.0)) + min(max(from_edge.x, from_edge.y), 0.0) - uRound;
  float shown = 1.0 - smoothstep(-0.001, 0.001, outside);
  if (shown <= 0.0) return behind;
  vec2 to = bent(in_window);
  to = to / (1.0 + dot(uLean, to)) * vec2(ratio, 1.0);
  float c = cos(uMove.w);
  float s = sin(uMove.w);
  to = vec2(c * to.x - s * to.y, s * to.x + c * to.y) / uMove.x / vec2(ratio, 1.0) - uMove.yz;
  vec2 part = uPictureRatio > ratio ? vec2(ratio / uPictureRatio, 1.0) : vec2(1.0, uPictureRatio / ratio);
  vec2 uv;
  if (uWhole > 0.5) {
    vec2 room = uPictureRatio > ratio ? vec2(1.0, uPictureRatio / ratio) : vec2(ratio / uPictureRatio, 1.0);
    uv = to * room + 0.5;
    vec2 past = abs(uv - 0.5) - 0.5;
    if (max(past.x, past.y) > 0.0) return behind;
  } else {
    uv = to * part + 0.5 + uFocus * 0.5 * (1.0 - part) * vec2(1.0, -1.0);
  }
  vec3 color = dyed(toned(taken(uv), soft(at)), in_window, uv) + uLight;
  return mix(behind, color, shown);
}
"""

    private const val CHANGES = """
vec3 old(vec2 at) { return uHasKept > 0.5 ? texture2D(uKept, at).rgb : vec3(0.0); }

vec3 beside(vec2 at) { return at.x < 1.0 ? old(at) : now(at - vec2(1.0, 0.0)); }

vec3 either(vec2 at) { return uDone < 0.5 ? old(mirrored(at)) : now(mirrored(at)); }

vec3 turned(vec2 at, float size, float angle) {
  vec2 to = (at - 0.5) * vec2(uRatio, 1.0);
  float c = cos(angle);
  float s = sin(angle);
  return either(vec2(c * to.x - s * to.y, s * to.x + c * to.y) / size / vec2(uRatio, 1.0) + 0.5);
}

float bounced(float t) {
  float down = t < 0.6 ? pow(t / 0.6, 2.0) : 1.0 - 0.09 * sin((t - 0.6) / 0.4 * 3.1416);
  return min(down, 1.0);
}
"""

    /** A whole step of [Cut.ZOOM] and [Cut.SPIN], with nine pictures on the way. */
    private fun through(spin: String) = """
  float away = t < 0.5 ? pow(t * 2.0, 2.0) : -pow(2.0 - t * 2.0, 2.0);
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 9; i++) {
    float trail = 1.0 + (float(i) / 8.0 - 0.5) * abs(away) * 0.5;
    sum += turned(at, mix(1.0 + away * 0.62 * trail, 1.0 + abs(away) * 0.35, $spin), away * 1.5 * trail * $spin);
  }
  return sum / 9.0;"""

    private val changes = mapOf(
        Cut.DISSOLVE to "return mix(old(at), now(at), t * t * (3.0 - 2.0 * t));",
        Cut.BLACK to "return t < 0.45 ? old(at) * (1.0 - t / 0.45) : now(at) * (t - 0.45) / 0.55;",
        Cut.FLASH to "return now(at) + (1.0 - t) * (1.0 - t) * vec3(0.8, 0.77, 0.7);",
        Cut.PUSH to "return beside(vec2(at.x + eased(t), at.y));",
        Cut.WHIP to """
  float speed = 1.0 - abs(2.0 * t - 1.0);
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 9; i++) sum += beside(vec2(clamp(at.x + eased(t) + (float(i) / 8.0 - 0.5) * speed * 0.42, 0.0, 2.0), at.y));
  return sum / 9.0;""",
        Cut.ZOOM to through("0.0"),
        Cut.SPIN to through("1.0"),
        Cut.GLITCH to """
  float beat = floor(t * 7.0);
  float row = floor(at.y * 16.0);
  float off = (noise(vec2(row, beat)) - 0.5) * 0.22 * (1.0 - t);
  float later = step(noise(vec2(beat, row * 0.37)), t * 1.2);
  vec2 to = vec2(fract(at.x + off), at.y);
  vec2 split = vec2(0.018 * (1.0 - t), 0.0);
  vec3 left = later > 0.5 ? now(to + split) : old(to + split);
  vec3 right = later > 0.5 ? now(to - split) : old(to - split);
  return vec3(left.r, right.g, right.b);""",
        Cut.WIPE to """
  float edge = 1.0 - eased(t);
  float line = 1.0 - smoothstep(0.0, 0.006, abs(at.x - edge));
  return mix(at.x > edge ? now(at) : old(at), vec3(1.0), line);""",
        Cut.CIRCLE to """
  float far = length((at - 0.5) * vec2(uRatio, 1.0));
  float reach = eased(t) * length(vec2(uRatio, 1.0)) * 0.52;
  return mix(now(at), old(at), smoothstep(reach - 0.02, reach, far));""",
        Cut.LIFT to """
  float y = at.y - eased(t);
  return y >= 0.0 ? old(vec2(at.x, y)) : now(vec2(at.x, y + 1.0));""",
        Cut.DROP to """
  float edge = 1.0 - bounced(t);
  return at.y > edge ? now(vec2(at.x, at.y - edge)) : old(at) * (0.55 + 0.45 * smoothstep(0.0, 0.12, edge - at.y)) * (1.0 - 0.4 * t);""",
        Cut.COVER to """
  float edge = 1.0 - eased(t);
  if (at.x > edge) return now(vec2(at.x - edge, at.y));
  return old(vec2(at.x + (1.0 - edge) * 0.3, at.y)) * (1.0 - 0.45 * t) * (0.6 + 0.4 * smoothstep(0.0, 0.1, edge - at.x));""",
        Cut.DOORS to """
  float half_open = eased(t) * 0.5;
  float x = at.x < 0.5 ? at.x + half_open : at.x - half_open;
  bool inside = at.x < 0.5 ? x > 0.5 : x < 0.5;
  if (!inside) return old(vec2(x, at.y)) * (1.0 - 0.5 * smoothstep(0.42, 0.5, 0.5 - abs(x - 0.5)) * t);
  return now((at - 0.5) * mix(0.8, 1.0, eased(t)) + 0.5) * (0.4 + 0.6 * t);""",
        Cut.BLINDS to """
  float part = fract(at.y * 8.0);
  float open = clamp(t * 1.7 - (1.0 - at.y) * 0.7, 0.0, 1.0);
  return part < open ? now(at) : old(at) * (1.0 - 0.45 * open * smoothstep(0.0, 0.25, 0.25 - (part - open)));""",
        Cut.SLICES to """
  float column = floor(at.x * 6.0);
  float way = mod(column, 2.0) * 2.0 - 1.0;
  float y = at.y + way * eased(clamp(t * 1.5 - column / 5.0 * 0.5, 0.0, 1.0));
  return y >= 0.0 && y <= 1.0 ? old(vec2(at.x, y)) : now(vec2(at.x, y - way));""",
        Cut.TILES to """
  vec2 count = vec2(5.0, floor(5.0 / uRatio + 0.5));
  vec2 cell = floor(at * count);
  vec2 in_cell = fract(at * count) - 0.5;
  float turn = clamp(t * 1.8 - (cell.x / count.x + 1.0 - cell.y / count.y) * 0.4, 0.0, 1.0);
  float width = max(abs(cos(turn * 3.1416)), 0.02);
  float x = in_cell.x / width;
  if (abs(x) > 0.5) return vec3(0.05);
  vec2 to = (cell + vec2(x, in_cell.y) + 0.5) / count;
  return (turn < 0.5 ? old(to) : now(to)) * (0.45 + 0.55 * width);""",
        Cut.PIXELS to """
  float near = 1.0 - abs(2.0 * t - 1.0);
  vec2 count = floor(mix(130.0, 11.0, smoothstep(0.0, 0.9, near)) * vec2(1.0, 1.0 / uRatio));
  vec2 to = (floor(at * count) + 0.5) / count;
  return mix(old(to), now(to), step(0.5, t + (noise(to) - 0.5) * 0.3));""",
        Cut.RIPPLE to """
  vec2 from_middle = (at - 0.5) * vec2(uRatio, 1.0);
  float far = length(from_middle);
  vec2 off = from_middle / max(far, 0.001) * sin(far * 46.0 - t * 22.0) * 0.022 * sin(t * 3.1416);
  vec2 to = mirrored(at + off);
  return mix(old(to), now(to), smoothstep(0.0, 0.22, t * 1.1 - far * 0.7));""",
        Cut.INK to """
  float thick = clouds(at * vec2(uRatio, 1.0) * 5.0) * 0.75 + length((at - 0.5) * vec2(uRatio, 1.0)) * 0.55;
  float edge = t * 1.25;
  return mix(now(at), old(at) * (1.0 - 0.5 * (1.0 - smoothstep(edge, edge + 0.14, thick))), smoothstep(edge - 0.03, edge + 0.01, thick));""",
        Cut.BURN to """
  float left = clouds(at * vec2(uRatio, 1.0) * 6.0) * 0.6 + at.y * 0.5;
  float edge = t * 1.25 - 0.05;
  vec3 color = left < edge ? now(at) : old(at) * smoothstep(0.0, 0.1, left - edge);
  float ember = 1.0 - smoothstep(0.0, 0.035, abs(left - edge));
  return color + ember * vec3(1.0, 0.5, 0.12);""",
        Cut.HEART to """
  vec2 p = (at - vec2(0.5, 0.48)) * vec2(uRatio, 1.0) / (0.02 + eased(t) * 1.25);
  float a = dot(p, p) - 0.16;
  float inside = a * a * a - p.x * p.x * p.y * p.y * p.y * 2.2;
  return inside < 0.0 ? now(at) : old(at) * (1.0 - 0.35 * t);""",
        Cut.CLOCK to """
  vec2 p = (at - 0.5) * vec2(uRatio, 1.0);
  float hour = fract(atan(p.x, p.y) / 6.2832 + 1.0);
  float edge = eased(t);
  float line = (1.0 - smoothstep(0.0, 0.004, abs(hour - edge) * length(p) * 4.0)) * step(0.01, t);
  return mix(hour < edge ? now(at) : old(at), vec3(1.0), line);""",
        Cut.SLANT to """
  float far = (at.x + (1.0 - at.y) * 0.45) / 1.45;
  float edge = 1.12 - eased(t) * 1.24;
  if (far > edge) return now(at);
  if (far > edge - 0.035) return vec3(0.97);
  if (far > edge - 0.055) return old(at);
  if (far > edge - 0.07) return vec3(0.97);
  return old(at);""",
        Cut.CUBE to """
  float turn = eased(t);
  float edge = 1.0 - turn;
  if (at.x < edge) {
    float x = at.x / edge;
    float y = (at.y - 0.5) * (1.0 + 0.45 * turn * (1.0 - x)) + 0.5;
    return y < 0.0 || y > 1.0 ? vec3(0.0) : old(vec2(x, y)) * (1.0 - 0.6 * turn);
  }
  float x = (at.x - edge) / turn;
  float y = (at.y - 0.5) * (1.0 + 0.45 * edge * x) + 0.5;
  return y < 0.0 || y > 1.0 ? vec3(0.0) : now(vec2(x, y)) * (0.4 + 0.6 * turn);""",
        Cut.FLIP to """
  float turn = eased(t) * 3.1416;
  float c = cos(turn);
  vec2 p = (at - 0.5) * (1.0 + 0.25 * sin(turn));
  float x = p.x / max(abs(c), 0.01);
  float y = p.y * (1.0 - x * sin(turn) * 0.5 * sign(c));
  if (max(abs(x), abs(y)) > 0.5) return soft(at) * 0.3;
  return (c > 0.0 ? old(vec2(x, y) + 0.5) : now(vec2(x, y) + 0.5)) * (0.5 + 0.5 * abs(c));""",
        Cut.BLUR to """
  float wide = sin(t * 3.1416) * 0.05;
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 14; i++) {
    float far = sqrt((float(i) + 0.5) / 14.0) * wide;
    vec2 to = mirrored(at + vec2(cos(float(i) * 2.4) / uRatio, sin(float(i) * 2.4)) * far);
    sum += mix(old(to), now(to), smoothstep(0.3, 0.7, t));
  }
  return sum / 14.0 * (1.0 + 0.12 * sin(t * 3.1416));""",
        Cut.SWIRL to """
  vec2 p = (at - 0.5) * vec2(uRatio, 1.0);
  float near = max(0.0, 1.0 - length(p) * 1.5);
  float angle = near * near * sin(t * 3.1416) * 6.5;
  p = vec2(cos(angle) * p.x - sin(angle) * p.y, sin(angle) * p.x + cos(angle) * p.y) / vec2(uRatio, 1.0) + 0.5;
  p = mirrored(p);
  return mix(old(p), now(p), smoothstep(0.35, 0.65, t));""",
        Cut.TEAR to """
  float rough = (even(vec2(at.y * 34.0, 1.7)) - 0.5) * 0.03 + (even(vec2(at.y * 9.0, 4.2)) - 0.5) * 0.06;
  float edge = 1.1 - eased(t) * 1.25 + rough + (at.y - 0.5) * 0.12;
  float torn = 0.018 + 0.03 * even(vec2(at.y * 21.0, 9.1));
  if (at.x > edge) return now(at) * (0.55 + 0.45 * smoothstep(0.0, 0.06, at.x - edge));
  if (at.x > edge - torn) return vec3(0.95, 0.93, 0.89) - 0.08 * noise(floor(at * 420.0));
  return old(at);""",
        Cut.FLARE to """
  float far = at.x + (at.y - 0.5) * 0.35 - (t * 1.9 - 0.45);
  float shine = exp(-far * far * 9.0) * sin(t * 3.1416);
  return mix(old(at), now(at), smoothstep(0.3, 0.7, t)) + shine * vec3(1.15, 0.62, 0.3) + shine * shine * 0.5;""",
        Cut.STROBE to """
  float step_of = floor(t * 6.0);
  vec3 color = mod(step_of, 2.0) < 0.5 ? now(at) : old(at);
  return color + pow(1.0 - fract(t * 6.0), 3.0) * 0.55;""",
        Cut.FISHEYE to """
  vec2 p = (at - 0.5) * vec2(uRatio, 1.0);
  float round_by = sin(t * 3.1416);
  p *= 1.0 - round_by * 0.55 + round_by * dot(p, p) * 2.6;
  return either(p / vec2(uRatio, 1.0) + 0.5) + round_by * 0.08;""",
        Cut.SHUTTER to """
  vec2 p = (at - 0.5) * vec2(uRatio, 1.0);
  float angle = atan(p.y, p.x) + t * 1.2;
  float blade = 1.0472;
  float far = cos(floor(0.5 + angle / blade) * blade - angle) * length(p);
  float open = abs(2.0 * t - 1.0) * length(vec2(uRatio, 1.0)) * 0.55;
  vec3 color = t < 0.5 ? old(at) : now(at);
  return far < open ? color : vec3(0.05 + 0.05 * fract((angle + far * 3.0) / blade));""",
        Cut.PAGE to """
  float edge = 1.0 - eased(t) * 1.3;
  if (at.x > edge) return now(at) * (0.5 + 0.5 * smoothstep(0.0, 0.16, at.x - edge));
  float width = min(0.3, (1.0 - edge) * 0.5);
  if (at.x > edge - width) {
    float bend = (edge - at.x) / max(width, 0.001);
    return old(vec2(clamp(2.0 * edge - at.x, 0.0, 1.0), at.y)) * 0.18 + vec3(0.78, 0.77, 0.74) * (0.72 + 0.28 * sin(bend * 2.6));
  }
  return old(at) * (0.6 + 0.4 * smoothstep(0.0, 0.08, edge - width - at.x));""",
    )

    /** What an [Effect] does: [bent] moves places in the window, [taken] reads the picture, and [dyed] changes its colors. */
    private class Trick(val bent: String = "return at;", val taken: String = "return picture(uv);", val dyed: String = "return color;") {
        val code get() = "vec2 bent(vec2 at) {\n$bent\n}\nvec3 taken(vec2 uv) {\n$taken\n}\nvec3 dyed(vec3 color, vec2 at, vec2 uv) {\n$dyed\n}\n"
    }

    private const val PEN = "vec3 paper = vec3(0.96, 0.94, 0.89) - 0.05 * even(at * 90.0);\n  vec3 drawn = paper * (1.0 - smoothstep(0.1, 0.65, outline(uv)) * 0.9) * (0.82 + 0.18 * smoothstep(0.15, 0.6, light(color)));"

    private val tricks = mapOf(
        Effect.SPLIT to Trick(
            taken = """
  vec2 off = vec2(0.003 + 0.02 * exp(-6.0 * uBeat), 0.0);
  return vec3(picture(uv + off).r, picture(uv).g, picture(uv - off).b);""",
        ),
        Effect.MIRROR to Trick(bent = "return vec2(abs(at.x) - 0.25, at.y);"),
        Effect.TRIPLE to Trick(
            bent = """
  float band = floor((at.y + 0.5) * 2.999);
  return vec2(at.x + (band - 1.0) * 0.05 * sin(uTime * 1.3), (fract((at.y + 0.5) * 2.999) - 0.5) / 3.0) * (1.0 - 0.14 * abs(band - 1.0));""",
            dyed = """
  float line = abs(fract((at.y + 0.5) * 2.999 + 0.5) - 0.5);
  return color * smoothstep(0.012, 0.02, line);""",
        ),
        Effect.QUAD to Trick(
            bent = """
  vec2 tile = floor((at + 0.5) * 1.999);
  vec2 to = fract((at + 0.5) * 1.999) - 0.5;
  return vec2(mod(tile.x + tile.y, 2.0) > 0.5 ? -to.x : to.x, to.y);""",
            dyed = """
  float odd = mod(dot(floor((at + 0.5) * 1.999), vec2(1.0)), 2.0);
  vec3 dye = mix(vec3(light(color)) * mix(vec3(0.25), uTint, 0.8) * 1.5, color, 0.35);
  return mix(color, dye, odd);""",
        ),
        Effect.FISHEYE to Trick(
            bent = """
  vec2 p = at * vec2(ratio, 1.0);
  return at * (0.62 + 1.15 * dot(p, p) / (0.25 + 0.25 * ratio * ratio) * 0.5);""",
            dyed = "return color * (1.0 - 0.55 * smoothstep(0.42, 0.62, length(at)));",
        ),
        Effect.KALEIDO to Trick(
            bent = """
  vec2 p = at * vec2(ratio, 1.0);
  float part = 1.0472;
  float angle = abs(mod(atan(p.y, p.x) + uTime * 0.12, part) - part * 0.5) + uTime * 0.05;
  return (mirrored(vec2(cos(angle) / ratio, sin(angle)) * length(p) * 0.9 + 0.5) - 0.5) * 0.98;""",
        ),
        Effect.WAVE to Trick(bent = "return at * 0.97 + vec2(sin(at.y * 17.0 + uTime * 2.6) * 0.011, cos(at.x * 11.0 + uTime * 2.1) * 0.007);"),
        Effect.PIXELS to Trick(
            taken = """
  float clear = smoothstep(0.0, 0.7, uSince);
  if (clear >= 1.0) return picture(uv);
  vec2 count = floor(mix(12.0, 96.0, clear * clear) * vec2(uPictureRatio, 1.0) / min(uPictureRatio, 1.0));
  return picture((floor(uv * count) + 0.5) / count);""",
        ),
        Effect.EDGES to Trick(
            dyed = """
  float line = smoothstep(0.12, 0.75, outline(uv));
  vec3 other = uTint.gbr;
  return color * 0.42 + mix(uTint, other, 0.5 + 0.5 * sin(at.y * 5.0 + uTime * 1.7)) * line * (1.15 + 0.6 * exp(-6.0 * uBeat));""",
        ),
        Effect.SKETCH to Trick(dyed = "$PEN\n  return mix(drawn, color, smoothstep(-0.12, 0.12, (uGone - 0.28) * 2.4 - (0.5 - at.y) - 0.15 * even(at * 14.0)));"),
        Effect.COMIC to Trick(
            dyed = """
  vec3 flat_one = floor(color * 4.0 + 0.5) / 4.0;
  flat_one = mix(color, mix(vec3(light(flat_one)), flat_one, 1.2), 0.75);
  vec2 dot_at = fract(mat2(0.707, -0.707, 0.707, 0.707) * at * vec2(ratio, 1.0) * 62.0) - 0.5;
  float dot_one = 1.0 - smoothstep(0.0, 0.08, length(dot_at) - (1.0 - light(color)) * 0.42);
  return mix(flat_one, flat_one * 0.8, dot_one) * (1.0 - smoothstep(0.35, 0.8, outline(uv)) * 0.85);""",
        ),
        Effect.BLOOM to Trick(
            dyed = """
  vec3 near = softened(uv);
  vec3 glow = near * near * mix(vec3(1.0), uTint, 0.3) * (0.5 + 0.35 * exp(-4.0 * uBeat));
  return 1.0 - (1.0 - color * 0.94) * (1.0 - clamp(glow, 0.0, 0.8));""",
        ),
        Effect.RUSH to Trick(
            taken = """
  float force = 0.03 + 0.17 * exp(-5.0 * uBeat);
  vec3 sum = vec3(0.0);
  for (int i = 0; i < 8; i++) sum += picture(0.5 + (uv - 0.5) * (1.0 - float(i) / 7.0 * force));
  return sum / 8.0;""",
        ),
        Effect.REVEAL to Trick(dyed = "return mix(vec3(light(color)) * 0.94, color, smoothstep(-0.1, 0.1, uGone * 1.7 - 0.35 - length(at * vec2(ratio, 1.0))));"),
        Effect.FOCUS to Trick(dyed = "return mix(softened(uv), color, smoothstep(0.1, 0.95, uSince));"),
        Effect.SWEEP to Trick(
            dyed = """
  float far = abs(at.x + at.y * 0.45 - (fract(uTime * 0.42) * 2.6 - 1.3));
  return color + (1.0 - smoothstep(0.0, 0.16, far)) * 0.34 + (1.0 - smoothstep(0.0, 0.02, abs(far - 0.2))) * 0.1;""",
        ),
        Effect.RAIN to Trick(
            bent = """
  loose = 1.0;
  vec2 off = vec2(0.0);
  for (int i = 0; i < 3; i++) {
    float many = 10.0 + float(i) * 8.0;
    vec2 p = at * vec2(ratio, 1.0) * many;
    p.y += uTime * (0.55 - float(i) * 0.2) + noise(vec2(floor(p.x), float(i))) * 9.0;
    vec2 cell = floor(p);
    float kind = noise(cell + float(i) * 17.0);
    vec2 from = fract(p) - 0.5 - (vec2(noise(cell + 3.1), noise(cell + 7.7)) - 0.5) * 0.4;
    float wide = 0.06 + 0.2 * kind;
    float inside = (1.0 - smoothstep(wide * 0.75, wide, length(from * vec2(1.0, 0.8)))) * step(0.55, kind);
    off = mix(off, -from * vec2(1.0 / ratio, 1.0) * 0.55, inside);
    loose = mix(loose, 0.0, inside);
  }
  return at + off;""",
            dyed = "return mix(color * 1.05 + 0.03, softened(uv) * 0.82, loose * 0.66);",
        ),
        Effect.STROBE to Trick(dyed = "return mix(color * 0.94, vec3(1.0), exp(-13.0 * uBeat) * 0.6);"),
        Effect.TILT to Trick(
            dyed = """
  vec3 rich = mix(vec3(light(color)), color, 1.3) * 1.05;
  vec3 near = softened(uv);
  return mix(rich, mix(vec3(light(near)), near, 1.25), smoothstep(0.09, 0.3, abs(at.y + 0.04)));""",
        ),
        Effect.DREAM to Trick(
            dyed = """
  vec3 near = softened(uv);
  vec3 dreamt = 1.0 - (1.0 - color * 0.95) * (1.0 - near * near * 0.5);
  return mix(dreamt, mix(near, uTint, 0.22) * 0.5 + 0.5, smoothstep(0.34, 0.72, length(at)) * 0.6) * (0.98 - 0.04 * sin(uTime * 1.4));""",
        ),
        Effect.SPLASH to Trick(
            dyed = """
  float warm = smoothstep(0.06, 0.24, color.r - max(color.b, color.g * 0.82));
  return mix(vec3(light(color)) * 0.95, mix(vec3(light(color)), color, 1.25), warm);""",
        ),
        Effect.NEGATIVE to Trick(dyed = "return mix(color, 1.0 - color, 1.0 - step(0.09, uBeat));"),
        Effect.PRISM to Trick(
            taken = """
  vec3 sum = picture(uv) * 0.58;
  for (int i = 0; i < 3; i++) {
    float angle = uTime * 0.5 + float(i) * 2.094;
    vec3 dye = i == 0 ? vec3(1.3, 0.75, 0.75) : i == 1 ? vec3(0.75, 1.3, 0.85) : vec3(0.75, 0.85, 1.4);
    sum += picture(uv + vec2(cos(angle) / uPictureRatio, sin(angle)) * (0.045 + 0.03 * exp(-5.0 * uBeat))) * dye * 0.17;
  }
  return sum;""",
        ),
        Effect.DUOTONE to Trick(dyed = "float bright = smoothstep(0.04, 0.96, light(color));\n  return bright < 0.5 ? mix(uTint * 0.12, uTint, bright * 2.0) : mix(uTint, vec3(1.0, 0.97, 0.92), bright * 2.0 - 1.0);"),
        Effect.SPOTLIGHT to Trick(
            dyed = """
  vec2 middle = vec2(sin(uTime * 0.9) * 0.16, 0.04 + cos(uTime * 0.7) * 0.07);
  float far = length((at - middle) * vec2(ratio, 1.0));
  return color * (0.22 + 0.8 * (1.0 - smoothstep(0.14, 0.34, far)));""",
        ),
        Effect.SCAN to Trick(
            bent = """
  float far = dot(at, at);
  return at * (0.96 + 0.16 * far);""",
            taken = "vec2 off = vec2(0.0024, 0.0);\n  return vec3(picture(uv + off).r, picture(uv).g, picture(uv - off).b);",
            dyed = """
  float line = 0.91 + 0.09 * sin((at.y + 0.5) * 760.0);
  float roll = 1.0 + 0.12 * (1.0 - smoothstep(0.0, 0.12, abs(at.y + 0.5 - fract(uTime * 0.23) * 1.4 + 0.2)));
  float edge = 1.0 - smoothstep(0.455, 0.5, max(abs(at.x), abs(at.y)));
  return color * 1.08 * line * roll * edge;""",
        ),
        Effect.OLD_FILM to Trick(
            bent = "float frame = floor(uTime * 12.0);\n  return at * 0.985 + vec2(noise(vec2(frame, 1.0)) - 0.5, noise(vec2(frame, 2.0)) - 0.5) * 0.007;",
            dyed = """
  float frame = floor(uTime * 12.0);
  color *= 0.9 + 0.2 * noise(vec2(frame, 5.0));
  float scratch = 1.0 - smoothstep(0.0, 0.0022, abs(at.x + 0.5 - noise(vec2(floor(frame / 5.0), 3.0))));
  float dirt = step(0.9965, noise(floor(at * vec2(ratio, 1.0) * 70.0) + frame));
  return mix(color, vec3(0.93, 0.9, 0.82), scratch * 0.5 * step(0.35, noise(vec2(floor(frame / 5.0), 8.0)))) - dirt * 0.5;""",
        ),
        Effect.ECHO to Trick(
            bent = """
  float beat = 0.02 * exp(-6.0 * uBeat);
  vec2 to = at;
  for (int i = 0; i < 3; i++) if (max(abs(to.x), abs(to.y)) < 0.36 + beat) to /= 0.72 + 2.0 * beat;
  return to;""",
            dyed = """
  float far = max(abs(at.x), abs(at.y));
  float line = min(abs(far - 0.36), min(abs(far - 0.26), abs(far - 0.187)));
  return color * (0.62 + 0.38 * smoothstep(0.0, 0.03, line));""",
        ),
    )
}
