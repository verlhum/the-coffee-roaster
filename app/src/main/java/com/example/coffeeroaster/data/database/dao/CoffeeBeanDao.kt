package com.example.coffeeroaster.data.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.relation.CoffeeBeanWithProfilesAndSessions
import kotlinx.coroutines.flow.Flow

@Dao
interface CoffeeBeanDao {
    @Query("SELECT * FROM coffee_beans ORDER BY isFavorite DESC, name ASC")
    fun getAllBeans(): Flow<List<CoffeeBeanEntity>>

    @Query("SELECT * FROM coffee_beans WHERE id = :id")
    fun getBeanById(id: Long): Flow<CoffeeBeanEntity?>

    @Query("SELECT * FROM coffee_beans WHERE id = :id")
    suspend fun getBeanByIdDirect(id: Long): CoffeeBeanEntity?

    @Transaction
    @Query("SELECT * FROM coffee_beans WHERE id = :id")
    fun getBeanWithProfilesAndSessions(id: Long): Flow<CoffeeBeanWithProfilesAndSessions?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBean(bean: CoffeeBeanEntity): Long

    @Update
    suspend fun updateBean(bean: CoffeeBeanEntity)

    @Delete
    suspend fun deleteBean(bean: CoffeeBeanEntity)

    @Query("DELETE FROM coffee_beans WHERE id = :id")
    suspend fun deleteBeanById(id: Long)

    @Query("DELETE FROM coffee_beans")
    suspend fun deleteAllBeans()
}
