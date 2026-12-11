package com.expresstube.app

import android.app.Application
import com.expresstube.app.data.auth.AuthStore
import com.expresstube.app.data.network.InnerTubeClient
import com.expresstube.app.data.network.NewPipeDownloader
import com.expresstube.app.data.network.SponsorBlockClient
import com.expresstube.app.data.repository.YouTubeRepository
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import java.util.concurrent.TimeUnit

class ExpressTubeApp : Application() {

    lateinit var repository: YouTubeRepository
        private set

    override fun onCreate() {
        super.onCreate()

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        val authStore = AuthStore(this)
        NewPipe.init(NewPipeDownloader(okHttp, authStore))

        val innerTubeClient = InnerTubeClient(okHttp, authStore)
        val sponsorBlockClient = SponsorBlockClient(okHttp)

        repository = YouTubeRepository(
            authStore = authStore,
            innerTubeClient = innerTubeClient,
            sponsorBlockClient = sponsorBlockClient
        )
    }
}
