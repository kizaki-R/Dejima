package com.kizakiworks.dejima.privilege

import android.content.Context
import com.kizakiworks.dejima.safety.SnapshotStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** The values Dejima has replaced. Device-protected, so they can be restored before the first unlock. */
@Singleton
class Originals @Inject constructor(@ApplicationContext context: Context) :
    SnapshotStore(File(context.createDeviceProtectedStorageContext().filesDir, "snapshots.json"))
