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
void main() { gl_FragColor = texture2D(uPicture, vAt) * uAlpha; }"""

    /** The clip in its window with its colors, and the change from the last picture of the clip before. */
    const val SCENE = PRECISION + """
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
uniform vec4 uMove;
uniform float uLight;
uniform float uCut;
uniform float uDone;
uniform float uTime;
uniform vec3 uGain;
uniform vec3 uShadows;
uniform vec3 uLights;
uniform vec4 uTone;
uniform vec4 uDust;
uniform float uStrength;

float noise(vec2 at) { return fract(sin(dot(at, vec2(12.9898, 78.233))) * 43758.5453); }

vec3 toned(vec3 color, vec3 glow) {
  vec3 to = color * uGain;
  to = 1.0 - (1.0 - to) * (1.0 - glow * glow * uTone.w);
  to = (to - 0.5) * uTone.x + 0.5;
  float light = clamp(dot(to, vec3(0.299, 0.587, 0.114)), 0.0, 1.0);
  to = mix(vec3(light), to, uTone.y);
  to += uShadows * (1.0 - light) * (1.0 - light) + uLights * light * light;
  to = to * (1.0 - uTone.z) + uTone.z;
  return mix(color, clamp(to, 0.0, 1.0), uStrength);
}

vec3 soft(vec2 at) { return texture2D(uSoft, at).rgb; }

vec3 picture(vec2 at) {
  float loose = uDust.z * uStrength;
  if (loose <= 0.0) return texture2D(uFrame, at).rgb;
  at.x += (noise(vec2(floor(at.y * 240.0), floor(uTime * 24.0))) - 0.5) * 0.003 * loose;
  at.x += step(0.985, noise(vec2(floor(at.y * 26.0), floor(uTime * 9.0)))) * 0.02 * loose;
  return vec3(texture2D(uFrame, at + vec2(0.004 * loose, 0.0)).r, texture2D(uFrame, at).g, texture2D(uFrame, at - vec2(0.004 * loose, 0.0)).b);
}

vec3 now(vec2 at) {
  vec3 behind = toned(soft(at), soft(at)) * 0.6;
  if (uOnlySoft > 0.5) return behind;
  vec2 size = uWindow.zw - uWindow.xy;
  vec2 in_window = (at - uWindow.xy) / size - 0.5;
  float ratio = uRatio * size.x / size.y;
  vec2 from_edge = abs(in_window * vec2(ratio, 1.0)) - vec2(ratio, 1.0) * 0.5 + uRound;
  float outside = length(max(from_edge, 0.0)) + min(max(from_edge.x, from_edge.y), 0.0) - uRound;
  float shown = 1.0 - smoothstep(-0.001, 0.001, outside);
  if (shown <= 0.0) return behind;
  vec2 to = in_window * vec2(ratio, 1.0);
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
  vec3 color = toned(picture(uv), soft(at)) + uLight;
  return mix(behind, color, shown);
}

vec3 old(vec2 at) { return uHasKept > 0.5 ? texture2D(uKept, at).rgb : vec3(0.0); }

vec2 mirrored(vec2 at) { return 1.0 - abs(mod(at, 2.0) - 1.0); }

float eased(float t) { return t < 0.5 ? 4.0 * t * t * t : 1.0 - pow(-2.0 * t + 2.0, 3.0) * 0.5; }

vec3 beside(vec2 at) { return at.x < 1.0 ? old(at) : now(at - vec2(1.0, 0.0)); }

vec3 turned(vec2 at, float size, float angle) {
  vec2 to = (at - 0.5) * vec2(uRatio, 1.0);
  float c = cos(angle);
  float s = sin(angle);
  to = vec2(c * to.x - s * to.y, s * to.x + c * to.y) / size / vec2(uRatio, 1.0) + 0.5;
  return uDone < 0.5 ? old(mirrored(to)) : now(mirrored(to));
}

vec3 changing(vec2 at) {
  float t = uDone;
  if (uCut < 1.5) return mix(old(at), now(at), t * t * (3.0 - 2.0 * t));
  if (uCut < 2.5) return t < 0.45 ? old(at) * (1.0 - t / 0.45) : now(at) * (t - 0.45) / 0.55;
  if (uCut < 3.5) return now(at) + (1.0 - t) * (1.0 - t) * vec3(0.8, 0.77, 0.7);
  if (uCut < 4.5) return beside(vec2(at.x + eased(t), at.y));
  if (uCut < 5.5) {
    float speed = 1.0 - abs(2.0 * t - 1.0);
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 9; i++) sum += beside(vec2(clamp(at.x + eased(t) + (float(i) / 8.0 - 0.5) * speed * 0.42, 0.0, 2.0), at.y));
    return sum / 9.0;
  }
  if (uCut < 7.5) {
    float spin = step(6.5, uCut);
    float away = t < 0.5 ? pow(t * 2.0, 2.0) : -pow(2.0 - t * 2.0, 2.0);
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 9; i++) {
      float trail = 1.0 + (float(i) / 8.0 - 0.5) * abs(away) * 0.5;
      sum += turned(at, mix(1.0 + away * 0.62 * trail, 1.0 + abs(away) * 0.35, spin), away * 1.5 * trail * spin);
    }
    return sum / 9.0;
  }
  if (uCut < 8.5) {
    float beat = floor(t * 7.0);
    float row = floor(at.y * 16.0);
    float off = (noise(vec2(row, beat)) - 0.5) * 0.22 * (1.0 - t);
    float later = step(noise(vec2(beat, row * 0.37)), t * 1.2);
    vec2 to = vec2(fract(at.x + off), at.y);
    vec2 split = vec2(0.018 * (1.0 - t), 0.0);
    vec3 left = later > 0.5 ? now(to + split) : old(to + split);
    vec3 right = later > 0.5 ? now(to - split) : old(to - split);
    return vec3(left.r, right.g, right.b);
  }
  if (uCut < 9.5) {
    float edge = 1.0 - eased(t);
    float line = 1.0 - smoothstep(0.0, 0.006, abs(at.x - edge));
    return mix(at.x > edge ? now(at) : old(at), vec3(1.0), line);
  }
  float far = length((at - 0.5) * vec2(uRatio, 1.0));
  float reach = eased(t) * length(vec2(uRatio, 1.0)) * 0.52;
  return mix(now(at), old(at), smoothstep(reach - 0.02, reach, far));
}

void main() {
  vec3 color = uCut > 0.5 ? changing(vAt) : now(vAt);
  color *= 1.0 - uDust.x * uStrength * smoothstep(0.3, 0.78, length(vAt - 0.5));
  color += (noise(vAt * 731.0 + fract(uTime * 7.13)) - 0.5) * uDust.y * 0.22;
  color -= uDust.z * uStrength * 0.05 * step(0.5, fract(vAt.y * 180.0));
  gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}"""
}
