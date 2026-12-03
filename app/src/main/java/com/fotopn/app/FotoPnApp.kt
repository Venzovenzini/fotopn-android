package com.fotopn.app

import android.app.Application
import com.fotopn.app.data.PhotoRepository
import com.fotopn.app.net.AuthManager
import com.fotopn.app.net.Connectivity
import com.fotopn.app.net.GraphClient

class FotoPnApp : Application() {
    lateinit var repo: PhotoRepository
        private set
    lateinit var auth: AuthManager
        private set
    lateinit var graph: GraphClient
        private set
    lateinit var connectivity: Connectivity
        private set

    override fun onCreate() {
        super.onCreate()
        repo = PhotoRepository(this)
        auth = AuthManager(this)
        graph = GraphClient { auth.accessToken() }
        connectivity = Connectivity(this)
    }
}
