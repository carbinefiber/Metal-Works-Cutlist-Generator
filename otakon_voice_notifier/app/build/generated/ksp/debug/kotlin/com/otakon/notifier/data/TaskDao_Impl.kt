package com.otakon.notifier.`data`

import androidx.room.EntityDeleteOrUpdateAdapter
import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import javax.`annotation`.processing.Generated
import kotlin.Boolean
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.Flow

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class TaskDao_Impl(
  __db: RoomDatabase,
) : TaskDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfTaskEntity: EntityInsertAdapter<TaskEntity>

  private val __updateAdapterOfTaskEntity: EntityDeleteOrUpdateAdapter<TaskEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfTaskEntity = object : EntityInsertAdapter<TaskEntity>() {
      protected override fun createQuery(): String =
          "INSERT OR ABORT INTO `tasks` (`id`,`text`,`description`,`deadline`,`categoryId`,`done`,`notified`) VALUES (nullif(?, 0),?,?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: TaskEntity) {
        statement.bindLong(1, entity.id)
        statement.bindText(2, entity.text)
        statement.bindText(3, entity.description)
        val _tmpDeadline: String? = entity.deadline
        if (_tmpDeadline == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpDeadline)
        }
        val _tmpCategoryId: String? = entity.categoryId
        if (_tmpCategoryId == null) {
          statement.bindNull(5)
        } else {
          statement.bindText(5, _tmpCategoryId)
        }
        val _tmp: Int = if (entity.done) 1 else 0
        statement.bindLong(6, _tmp.toLong())
        val _tmp_1: Int = if (entity.notified) 1 else 0
        statement.bindLong(7, _tmp_1.toLong())
      }
    }
    this.__updateAdapterOfTaskEntity = object : EntityDeleteOrUpdateAdapter<TaskEntity>() {
      protected override fun createQuery(): String =
          "UPDATE OR ABORT `tasks` SET `id` = ?,`text` = ?,`description` = ?,`deadline` = ?,`categoryId` = ?,`done` = ?,`notified` = ? WHERE `id` = ?"

      protected override fun bind(statement: SQLiteStatement, entity: TaskEntity) {
        statement.bindLong(1, entity.id)
        statement.bindText(2, entity.text)
        statement.bindText(3, entity.description)
        val _tmpDeadline: String? = entity.deadline
        if (_tmpDeadline == null) {
          statement.bindNull(4)
        } else {
          statement.bindText(4, _tmpDeadline)
        }
        val _tmpCategoryId: String? = entity.categoryId
        if (_tmpCategoryId == null) {
          statement.bindNull(5)
        } else {
          statement.bindText(5, _tmpCategoryId)
        }
        val _tmp: Int = if (entity.done) 1 else 0
        statement.bindLong(6, _tmp.toLong())
        val _tmp_1: Int = if (entity.notified) 1 else 0
        statement.bindLong(7, _tmp_1.toLong())
        statement.bindLong(8, entity.id)
      }
    }
  }

  public override suspend fun insertTask(task: TaskEntity): Unit = performSuspending(__db, false,
      true) { _connection ->
    __insertAdapterOfTaskEntity.insert(_connection, task)
  }

  public override suspend fun updateTask(task: TaskEntity): Unit = performSuspending(__db, false,
      true) { _connection ->
    __updateAdapterOfTaskEntity.handle(_connection, task)
  }

  public override fun getPendingTasks(): Flow<List<TaskEntity>> {
    val _sql: String = "SELECT * FROM tasks WHERE done = 0 ORDER BY deadline ASC"
    return createFlow(__db, false, arrayOf("tasks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfText: Int = getColumnIndexOrThrow(_stmt, "text")
        val _columnIndexOfDescription: Int = getColumnIndexOrThrow(_stmt, "description")
        val _columnIndexOfDeadline: Int = getColumnIndexOrThrow(_stmt, "deadline")
        val _columnIndexOfCategoryId: Int = getColumnIndexOrThrow(_stmt, "categoryId")
        val _columnIndexOfDone: Int = getColumnIndexOrThrow(_stmt, "done")
        val _columnIndexOfNotified: Int = getColumnIndexOrThrow(_stmt, "notified")
        val _result: MutableList<TaskEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: TaskEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpText: String
          _tmpText = _stmt.getText(_columnIndexOfText)
          val _tmpDescription: String
          _tmpDescription = _stmt.getText(_columnIndexOfDescription)
          val _tmpDeadline: String?
          if (_stmt.isNull(_columnIndexOfDeadline)) {
            _tmpDeadline = null
          } else {
            _tmpDeadline = _stmt.getText(_columnIndexOfDeadline)
          }
          val _tmpCategoryId: String?
          if (_stmt.isNull(_columnIndexOfCategoryId)) {
            _tmpCategoryId = null
          } else {
            _tmpCategoryId = _stmt.getText(_columnIndexOfCategoryId)
          }
          val _tmpDone: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfDone).toInt()
          _tmpDone = _tmp != 0
          val _tmpNotified: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfNotified).toInt()
          _tmpNotified = _tmp_1 != 0
          _item =
              TaskEntity(_tmpId,_tmpText,_tmpDescription,_tmpDeadline,_tmpCategoryId,_tmpDone,_tmpNotified)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun getDoneTasks(): Flow<List<TaskEntity>> {
    val _sql: String = "SELECT * FROM tasks WHERE done = 1 ORDER BY deadline ASC"
    return createFlow(__db, false, arrayOf("tasks")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfText: Int = getColumnIndexOrThrow(_stmt, "text")
        val _columnIndexOfDescription: Int = getColumnIndexOrThrow(_stmt, "description")
        val _columnIndexOfDeadline: Int = getColumnIndexOrThrow(_stmt, "deadline")
        val _columnIndexOfCategoryId: Int = getColumnIndexOrThrow(_stmt, "categoryId")
        val _columnIndexOfDone: Int = getColumnIndexOrThrow(_stmt, "done")
        val _columnIndexOfNotified: Int = getColumnIndexOrThrow(_stmt, "notified")
        val _result: MutableList<TaskEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: TaskEntity
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpText: String
          _tmpText = _stmt.getText(_columnIndexOfText)
          val _tmpDescription: String
          _tmpDescription = _stmt.getText(_columnIndexOfDescription)
          val _tmpDeadline: String?
          if (_stmt.isNull(_columnIndexOfDeadline)) {
            _tmpDeadline = null
          } else {
            _tmpDeadline = _stmt.getText(_columnIndexOfDeadline)
          }
          val _tmpCategoryId: String?
          if (_stmt.isNull(_columnIndexOfCategoryId)) {
            _tmpCategoryId = null
          } else {
            _tmpCategoryId = _stmt.getText(_columnIndexOfCategoryId)
          }
          val _tmpDone: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfDone).toInt()
          _tmpDone = _tmp != 0
          val _tmpNotified: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfNotified).toInt()
          _tmpNotified = _tmp_1 != 0
          _item =
              TaskEntity(_tmpId,_tmpText,_tmpDescription,_tmpDeadline,_tmpCategoryId,_tmpDone,_tmpNotified)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getTaskById(id: Long): TaskEntity? {
    val _sql: String = "SELECT * FROM tasks WHERE id = ?"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, id)
        val _columnIndexOfId: Int = getColumnIndexOrThrow(_stmt, "id")
        val _columnIndexOfText: Int = getColumnIndexOrThrow(_stmt, "text")
        val _columnIndexOfDescription: Int = getColumnIndexOrThrow(_stmt, "description")
        val _columnIndexOfDeadline: Int = getColumnIndexOrThrow(_stmt, "deadline")
        val _columnIndexOfCategoryId: Int = getColumnIndexOrThrow(_stmt, "categoryId")
        val _columnIndexOfDone: Int = getColumnIndexOrThrow(_stmt, "done")
        val _columnIndexOfNotified: Int = getColumnIndexOrThrow(_stmt, "notified")
        val _result: TaskEntity?
        if (_stmt.step()) {
          val _tmpId: Long
          _tmpId = _stmt.getLong(_columnIndexOfId)
          val _tmpText: String
          _tmpText = _stmt.getText(_columnIndexOfText)
          val _tmpDescription: String
          _tmpDescription = _stmt.getText(_columnIndexOfDescription)
          val _tmpDeadline: String?
          if (_stmt.isNull(_columnIndexOfDeadline)) {
            _tmpDeadline = null
          } else {
            _tmpDeadline = _stmt.getText(_columnIndexOfDeadline)
          }
          val _tmpCategoryId: String?
          if (_stmt.isNull(_columnIndexOfCategoryId)) {
            _tmpCategoryId = null
          } else {
            _tmpCategoryId = _stmt.getText(_columnIndexOfCategoryId)
          }
          val _tmpDone: Boolean
          val _tmp: Int
          _tmp = _stmt.getLong(_columnIndexOfDone).toInt()
          _tmpDone = _tmp != 0
          val _tmpNotified: Boolean
          val _tmp_1: Int
          _tmp_1 = _stmt.getLong(_columnIndexOfNotified).toInt()
          _tmpNotified = _tmp_1 != 0
          _result =
              TaskEntity(_tmpId,_tmpText,_tmpDescription,_tmpDeadline,_tmpCategoryId,_tmpDone,_tmpNotified)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun deleteTask(id: Long) {
    val _sql: String = "DELETE FROM tasks WHERE id = ?"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, id)
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun clearDoneTasks() {
    val _sql: String = "DELETE FROM tasks WHERE done = 1"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
