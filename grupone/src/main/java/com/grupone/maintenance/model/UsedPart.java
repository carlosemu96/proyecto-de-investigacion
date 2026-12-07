package com.grupone.maintenance.model;

/** Repuesto consumido en una orden de mantenimiento. */
public class UsedPart {

    private String sparePartId;

    private Integer quantity;

    public UsedPart() {
    }

    public UsedPart(String sparePartId, Integer quantity) {
        this.sparePartId = sparePartId;
        this.quantity = quantity;
    }

    public String getSparePartId() {
        return sparePartId;
    }

    public void setSparePartId(String sparePartId) {
        this.sparePartId = sparePartId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
