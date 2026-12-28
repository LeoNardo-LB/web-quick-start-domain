package ${package}.infrastructure.inventory;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** MyBatis mapper for stock reservations. */
@Mapper
public interface StockReservationMapper {

    StockReservationRow selectByOrderRef(@Param("orderId") String orderId);

    int update(StockReservationRow row);

    int insert(StockReservationRow row);
}
