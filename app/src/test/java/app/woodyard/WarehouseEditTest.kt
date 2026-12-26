package app.woodyard

import app.woodyard.data.sample.SampleRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WarehouseEditTest {
    @Test fun editKeepsWarehouseIdStockAndCost() = runBlocking {
        val repo = SampleRepository()
        repo.login("03001234567", "secret123", true)
        repo.openBusiness("b1")
        val before = repo.warehouses().first()
        val w = before.first()
        val updated = repo.saveWarehouse(w.copy(name = "Renamed", photo = "new-photo"), 0.0)
        val after = repo.warehouses().first()
        assertEquals(before.size, after.size)
        assertEquals(w.id, updated.id)
        assertEquals(w.stockKg, updated.stockKg, 0.0)
        assertEquals(w.avgCostPerMunn, updated.avgCostPerMunn, 0.0)
        assertEquals("new-photo", after.single { it.id == w.id }.photo)
        assertEquals("Renamed", after.single { it.id == w.id }.name)
    }
}
