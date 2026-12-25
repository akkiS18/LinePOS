package uz.pos.electro.data.repository

import kotlinx.coroutines.flow.Flow
import androidx.room.withTransaction
import uz.pos.electro.data.local.AppDatabase
import uz.pos.electro.data.local.dao.ProductDao
import uz.pos.electro.data.local.dao.ProductStockDao
import uz.pos.electro.data.local.dao.WarehouseDao
import uz.pos.electro.data.local.entity.ProductStockEntity
import uz.pos.electro.data.local.entity.WarehouseEntity
import uz.pos.electro.data.sync.LocalSyncManager
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

import kotlinx.coroutines.flow.combine

data class WarehouseWithStats(
    val warehouse: WarehouseEntity,
    val productCount: Int,
    val totalQuantity: Double,
    val totalStockValue: Double
)

@Singleton
class WarehouseRepository @Inject constructor(
    private val warehouseDao: WarehouseDao,
    private val database: AppDatabase,
    private val productStockDao: ProductStockDao,
    private val productDao: ProductDao,
    private val localSyncManager: LocalSyncManager
) {

    fun getAllWarehouses(): Flow<List<WarehouseEntity>> = warehouseDao.getAllWarehouses()

    fun getWarehousesWithStats(): Flow<List<WarehouseWithStats>> {
        return combine(
            warehouseDao.getAllWarehouses(),
            productStockDao.getAllProductStocks(),
            productDao.getAllProducts()
        ) { warehouses, allStocks, allProducts ->
            val productsByGuid = allProducts.filter { !it.isDeleted }.associateBy { it.guid }
            val stocksByWh = allStocks.groupBy { it.warehouseGuid }

            warehouses.map { wh ->
                val whStocks = (stocksByWh[wh.guid] ?: emptyList()).filter { productsByGuid.containsKey(it.productGuid) }
                val positiveStocks = whStocks.filter { it.quantity > 0.0 }
                val count = positiveStocks.size
                val totalQty = positiveStocks.sumOf { it.quantity }
                val totalVal = positiveStocks.sumOf { s ->
                    val prod = productsByGuid[s.productGuid]
                    ((if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) prod?.sellingPrice else prod?.costPrice) ?: 0.0) * s.quantity
                }

                WarehouseWithStats(
                    warehouse = wh,
                    productCount = count,
                    totalQuantity = totalQty,
                    totalStockValue = totalVal
                )
            }
        }
    }

    suspend fun getAllWarehousesList(): List<WarehouseEntity> = warehouseDao.getAllWarehousesList()

    suspend fun getPrimaryWarehouse(): WarehouseEntity? = warehouseDao.getPrimaryWarehouse()

    suspend fun saveWarehouse(name: String, isPrimary: Boolean, id: Long = 0L, guid: String = "") = database.withTransaction {
        val trimmedName = name.trim()
        require(trimmedName.isNotBlank()) { "Ombor nomini kiriting" }
        val existing = warehouseDao.getAllWarehousesList()
        val duplicate = existing.find {
            !it.isDeleted && it.name.trim().equals(trimmedName, ignoreCase = true) && (id == 0L || it.id != id) && (guid.isBlank() || it.guid != guid)
        }
        if (duplicate != null) {
            throw IllegalArgumentException("Bu nomdagi ombor allaqachon mavjud: '$trimmedName'")
        }
        val now = System.currentTimeMillis()
        database.openHelper.writableDatabase.execSQL("UPDATE sync_control SET current_group=? WHERE id=1",arrayOf(UUID.randomUUID().toString()))
        val whGuid = if (guid.isBlank()) "wh_${UUID.randomUUID()}" else guid

        if (isPrimary) {
            warehouseDao.clearPrimaryStatus()
        }

        val entity = WarehouseEntity(
            id = id,
            guid = whGuid,
            name = trimmedName,
            isPrimary = isPrimary,
            isDeleted = false,
            updatedAt = now
        )
        val insertedId = warehouseDao.insertWarehouse(entity)
        val toSend = entity.copy(id = if (id == 0L) insertedId else id)
        database.openHelper.writableDatabase.execSQL("UPDATE sync_control SET current_group='' WHERE id=1")
        localSyncManager.sendLiveWarehouse(toSend)
    }

    suspend fun setPrimaryWarehouse(guid: String) = database.withTransaction {
        database.openHelper.writableDatabase.execSQL("UPDATE sync_control SET current_group=? WHERE id=1",arrayOf(UUID.randomUUID().toString()))
        val now = System.currentTimeMillis()
        warehouseDao.clearPrimaryStatus()
        warehouseDao.setPrimaryWarehouse(guid, now)
        val wh = warehouseDao.getWarehouseByGuid(guid)
        if (wh != null) {
            localSyncManager.sendLiveWarehouse(wh)
        }
        database.openHelper.writableDatabase.execSQL("UPDATE sync_control SET current_group='' WHERE id=1")
    }

    suspend fun deleteWarehouse(guid: String) = database.withTransaction {
        val now = System.currentTimeMillis()
        warehouseDao.softDeleteWarehouse(guid, now)
        productStockDao.deleteStocksForWarehouse(guid)
        database.openHelper.writableDatabase.execSQL("""
            UPDATE products 
            SET stock_quantity = COALESCE((
                SELECT SUM(ps.quantity) 
                FROM product_stocks ps 
                JOIN warehouses w ON w.guid = ps.warehouse_guid AND w.is_deleted = 0 
                WHERE ps.product_guid = products.guid
            ), 0.0)
        """)
        val wh = warehouseDao.getWarehouseByGuid(guid)
        if (wh != null) {
            localSyncManager.sendLiveWarehouse(wh)
        }
    }

    fun getAllStocks(): Flow<List<ProductStockEntity>> = productStockDao.getAllProductStocks()

    fun getStocksForWarehouse(warehouseGuid: String): Flow<List<ProductStockEntity>> {
        return productStockDao.getStocksForWarehouse(warehouseGuid)
    }

    suspend fun getProductStockInWarehouse(productGuid: String, warehouseGuid: String): Double {
        return productStockDao.getProductStockInWarehouse(productGuid, warehouseGuid) ?: 0.0
    }

    suspend fun updateProductStockInWarehouse(productGuid: String, warehouseGuid: String, quantity: Double) = database.withTransaction {
        val now = System.currentTimeMillis()
        productStockDao.insertOrUpdateStock(
            ProductStockEntity(
                productGuid = productGuid,
                warehouseGuid = warehouseGuid,
                quantity = quantity,
                updatedAt = now
            )
        )
        // Umumiy tovar qoldig'ini yangilash
        val total = productStockDao.getTotalStockForProduct(productGuid)
        val product = productDao.getProductByGuid(productGuid)
        if (product != null) {
            productDao.updateProduct(product.copy(stockQuantity = total, updatedAt = now))
        }
    }

    suspend fun transferStock(productGuid: String, fromWh: String, toWh: String, quantity: Double) = database.withTransaction {
        if (quantity <= 0 || fromWh == toWh) return@withTransaction
        val now = System.currentTimeMillis()
        database.openHelper.writableDatabase.execSQL("UPDATE sync_control SET current_group=? WHERE id=1",arrayOf(UUID.randomUUID().toString()))
        productStockDao.transferStock(productGuid, fromWh, toWh, quantity, now)
        database.openHelper.writableDatabase.execSQL("UPDATE sync_control SET current_group='' WHERE id=1")
        localSyncManager.sendLiveStockTransfer(productGuid, fromWh, toWh, quantity)
    }
}
