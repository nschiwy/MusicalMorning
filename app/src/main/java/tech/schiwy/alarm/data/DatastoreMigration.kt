package tech.schiwy.alarm.data

interface DatastoreMigration {
  fun drop()

  fun insertDefaultAlarms()

  fun migrateDatabase()
}
