package tech.schiwy.alarm

import tech.schiwy.alarm.data.AlarmStore
import tech.schiwy.alarm.data.AlarmValue
import tech.schiwy.alarm.data.AlarmsRepository
import tech.schiwy.alarm.data.stores.InMemoryRxDataStoreFactory.Companion.inMemoryRxDataStore

class TestAlarmsRepository : AlarmsRepository {
  private var idCounter: Int = 0
  val createdRecords = mutableListOf<AlarmStore>()

  override fun create(): AlarmStore {
    val storeId = idCounter++
    val inMemory = inMemoryRxDataStore(AlarmValue(id = storeId))
    return object : AlarmStore {
          override var value = inMemory.value
          override val id: Int = storeId

          override fun delete() {
            createdRecords.removeIf { it.value.id == value.id }
          }
        }
        .also { createdRecords.add(it) }
  }

  override fun query(): List<AlarmStore> {
    return createdRecords
  }

  override var initialized: Boolean = true

  override fun awaitStored() {}
}
