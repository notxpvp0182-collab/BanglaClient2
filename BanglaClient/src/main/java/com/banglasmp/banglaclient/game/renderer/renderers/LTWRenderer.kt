package com.banglasmp.banglaclient.game.renderer.renderers

import com.banglasmp.banglaclient.game.renderer.RendererInterface

/** LTW (https://github.com/MojoLauncher/LTW, LGPL-3.0) */
object LTWRenderer : RendererInterface {
    override fun getRendererId(): String = "opengles3_ltw"
    override fun getUniqueIdentifier(): String = "6f1d2c9a-3b7e-4f55-9a41-2c8e7d0b4a11"
    override fun getRendererName(): String = "LTW (OpenGL ES 3)"
    override fun getMinMCVersion(): String = "1.17"
    override fun getRendererEnv(): Lazy<Map<String, String>> = lazy {
        mapOf(
            "LIBGL_ES" to "3",
            "LIBGL_NOERROR" to "1",
            "force_glsl_extensions_warn" to "true",
            "allow_higher_compat_version" to "true",
            "allow_glsl_extension_directive_midshader" to "true"
        )
    }
    override fun getDlopenLibrary(): Lazy<List<String>> = lazy { emptyList() }
    override fun getRendererLibrary(): String = "libltw.so"
    override fun getRendererEGL(): String = "libltw.so"
}
