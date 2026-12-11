package dev.localmobileagent

import android.app.Application
import dev.localmobileagent.models.LiteRtIntentParser
import dev.localmobileagent.models.LocalModelFiles

class LocalMobileAgentApp : Application() {
    internal val modelFiles by lazy { LocalModelFiles(this) }
    internal val intentParser by lazy { LiteRtIntentParser(modelFiles.intentModel, cacheDir) }
}
