package uz.pos.electro.data.model

import uz.pos.electro.data.local.entity.ProductEntity

data class CartItemModel(
    val product: ProductEntity,
    val quantity: Double,
    val priceAtSale: Double,
    val warehouseGuid: String? = null,
    val warehouseName: String? = null,
    /** Chegirmasiz asl narx (1-narx yoki 2-narx). null → 1-narx. */
    val listPrice: Double? = null
) {
    val totalPrice: Double
        get() = SaleAccounting.money(quantity * priceAtSale)

    val hasSellingPrice2: Boolean
        get() = product.sellingPrice2 != null && product.sellingPrice2 > 0

    val isPrice2Active: Boolean
        get() = hasSellingPrice2 && kotlin.math.abs(priceAtSale - (product.sellingPrice2 ?: 0.0)) < 0.01

    /** Chegirma hisoblanadigan asosiy narx. */
    val basePrice: Double
        get() = listPrice ?: product.sellingPrice

    /** Bir dona uchun chegirma (narx asl narxdan past bo'lsa). */
    val unitDiscount: Double
        get() = (basePrice - priceAtSale).coerceAtLeast(0.0)

    val lineDiscount: Double
        get() = SaleAccounting.money(unitDiscount * quantity)

    /** Chegirmagacha bo'lgan qator summasi. */
    val lineSubtotal: Double
        get() = SaleAccounting.money(totalPrice + lineDiscount)

    val isDiscounted: Boolean
        get() = unitDiscount > 0.5

    val hasWarehouse: Boolean
        get() = !warehouseName.isNullOrBlank()
}

