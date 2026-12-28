package ${package}.domain.inventory;

/** 预占生命周期：RESERVED 可确认或释放，之后不可逆。 */
public enum ReservationStatus {
    RESERVED,
    CONFIRMED,
    RELEASED
}
