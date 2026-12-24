package com.example.game.render

import android.opengl.GLES20

/**
 * Custom GLSL ES 2.0 shaders for vibrant sunlit battle royale visuals with atmospheric fog.
 */
object Shaders {
  val LIT_VERTEX_SHADER = """
    uniform mat4 uMVPMatrix;
    uniform mat4 uModelMatrix;
    uniform vec3 uLightDir;
    uniform vec4 uTint;
    uniform float uUseTint;
    uniform float uEmission;

    attribute vec3 aPosition;
    attribute vec3 aNormal;
    attribute vec4 aColor;

    varying vec4 vColor;
    varying float vDepth;

    void main() {
      vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
      vec3 worldNormal = normalize(mat3(uModelMatrix) * aNormal);
      float ndl = max(dot(worldNormal, normalize(uLightDir)), 0.0);
      // Warm sunlit top + soft sky-blue hemisphere fill for vibrant outdoor readability
      float hemi = worldNormal.y * 0.5 + 0.5;
      vec3 ambient = mix(vec3(0.32, 0.34, 0.42), vec3(0.56, 0.62, 0.72), hemi);
      vec3 sunColor = vec3(1.0, 0.92, 0.78);
      vec3 lit = ambient + sunColor * ndl * 0.74 + vec3(uEmission);

      vec4 baseCol = mix(aColor, uTint, uUseTint);
      vColor = vec4(min(baseCol.rgb * lit, vec3(1.0)), baseCol.a);

      vec4 clipPos = uMVPMatrix * vec4(aPosition, 1.0);
      vDepth = clipPos.w;
      gl_Position = clipPos;
    }
  """.trimIndent()

  val LIT_FRAGMENT_SHADER = """
    precision mediump float;
    uniform vec3 uFogColor;
    uniform float uFogDensity;
    uniform float uAlpha;

    varying vec4 vColor;
    varying float vDepth;

    void main() {
      float fogFactor = exp(-pow(max(vDepth, 0.0) * uFogDensity, 1.65));
      fogFactor = clamp(fogFactor, 0.0, 1.0);
      vec3 finalRgb = mix(uFogColor, vColor.rgb, fogFactor);
      gl_FragColor = vec4(finalRgb, vColor.a * uAlpha);
    }
  """.trimIndent()

  val UNLIT_VERTEX_SHADER = """
    uniform mat4 uMVPMatrix;
    uniform vec4 uColor;
    attribute vec3 aPosition;
    attribute vec4 aColor;
    uniform float uUseVertexColor;
    varying vec4 vColor;

    void main() {
      vColor = mix(uColor, aColor, uUseVertexColor);
      gl_Position = uMVPMatrix * vec4(aPosition, 1.0);
    }
  """.trimIndent()

  val UNLIT_FRAGMENT_SHADER = """
    precision mediump float;
    varying vec4 vColor;
    void main() {
      gl_FragColor = vColor;
    }
  """.trimIndent()

  fun createProgram(vertexCode: String, fragmentCode: String): Int {
    val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexCode)
    val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentCode)
    val program = GLES20.glCreateProgram()
    GLES20.glAttachShader(program, vertexShader)
    GLES20.glAttachShader(program, fragmentShader)
    GLES20.glLinkProgram(program)
    GLES20.glDeleteShader(vertexShader)
    GLES20.glDeleteShader(fragmentShader)
    return program
  }

  private fun compileShader(type: Int, code: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, code)
    GLES20.glCompileShader(shader)
    return shader
  }
}
