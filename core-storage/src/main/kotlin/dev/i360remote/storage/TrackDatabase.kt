package dev.i360remote.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import dev.i360remote.domain.ActivityStats
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.SessionRecorder
import dev.i360remote.domain.TransportKind
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cameraName: String?,
    val transport: String?,
    val startUtc: Long,
    val endUtc: Long? = null,
    val distanceM: Double = 0.0,
    val maxSpeedMps: Double = 0.0,
    val points: Int = 0,
)

@Entity(
    tableName = "track_points",
    foreignKeys = [ForeignKey(entity = SessionEntity::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId")],
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val utc: Long,
    val lat: Double,
    val lon: Double,
    val altitude: Double?,
    val speed: Double?,
    val bearing: Double?,
    val accuracy: Double?,
    val satellites: Int?,
)

@Dao
interface TrackDao {
    @Insert suspend fun insert(s: SessionEntity): Long
    @Insert suspend fun insert(p: TrackPointEntity)
    @Query("UPDATE sessions SET endUtc = :end, distanceM = :distance, maxSpeedMps = :maxSpeed, points = :points WHERE id = :id")
    suspend fun close(id: Long, end: Long, distance: Double, maxSpeed: Double, points: Int)
    @Query("SELECT * FROM sessions ORDER BY startUtc DESC") fun sessions(): Flow<List<SessionEntity>>
    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun session(id: Long): SessionEntity?
    @Query("SELECT * FROM track_points WHERE sessionId = :id ORDER BY utc") suspend fun points(id: Long): List<TrackPointEntity>
    @Query("DELETE FROM sessions WHERE id = :id") suspend fun delete(id: Long)
    /** Sesiones que quedaron abiertas por un cierre inesperado de la app. */
    @Query("UPDATE sessions SET endUtc = (SELECT MAX(utc) FROM track_points WHERE sessionId = sessions.id) WHERE endUtc IS NULL")
    suspend fun closeDangling()
}

@Database(entities = [SessionEntity::class, TrackPointEntity::class], version = 1, exportSchema = false)
abstract class TrackDatabase : RoomDatabase() {
    abstract fun dao(): TrackDao

    companion object {
        fun create(context: Context) = Room.databaseBuilder(context, TrackDatabase::class.java, "tracks.db").build()
    }
}

/** Implementación de [SessionRecorder] sobre Room. */
class RoomSessionRecorder(private val dao: TrackDao) : SessionRecorder {
    override suspend fun begin(cameraName: String?, transport: TransportKind?, startUtc: Long): Long =
        dao.insert(SessionEntity(cameraName = cameraName, transport = transport?.name, startUtc = startUtc))

    override suspend fun point(sessionId: Long, fix: GpsFix) = dao.insert(
        TrackPointEntity(
            sessionId = sessionId, utc = fix.utcMillis, lat = fix.latitude, lon = fix.longitude, altitude = fix.altitudeM,
            speed = fix.speedMps, bearing = fix.bearingDeg, accuracy = fix.horizontalAccuracyM, satellites = fix.satellites,
        ),
    )

    override suspend fun end(sessionId: Long, endUtc: Long, stats: ActivityStats) =
        dao.close(sessionId, endUtc, stats.distanceM, stats.maxSpeedMps, stats.points)
}
