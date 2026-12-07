package com.grupone.maintenance.model;

/** Tipos de movimiento del kardex de repuestos. */
public enum MovementType {
    /** Saldo inicial al registrar el repuesto o al activar el kardex. */
    INITIAL(true, "Saldo inicial"),
    /** Entrada por compra (actualiza el costo promedio). */
    PURCHASE(true, "Compra"),
    /** Entrada por devolucion de una orden cancelada o eliminada. */
    ORDER_RETURN(true, "Devolución de orden"),
    /** Entrada por ajuste de inventario (conteo fisico). */
    ADJUSTMENT_IN(true, "Ajuste positivo"),
    /** Salida por consumo en una orden de mantenimiento. */
    ORDER_CONSUMPTION(false, "Consumo en orden"),
    /** Salida por devolucion al proveedor. */
    SUPPLIER_RETURN(false, "Devolución a proveedor"),
    /** Salida por ajuste de inventario (merma, dano, conteo fisico). */
    ADJUSTMENT_OUT(false, "Ajuste negativo");

    private final boolean inbound;
    private final String label;

    MovementType(boolean inbound, String label) {
        this.inbound = inbound;
        this.label = label;
    }

    public boolean isInbound() {
        return inbound;
    }

    public String getLabel() {
        return label;
    }
}
