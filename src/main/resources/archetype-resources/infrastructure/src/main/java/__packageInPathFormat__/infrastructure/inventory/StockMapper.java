package ${package}.infrastructure.inventory;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** MyBatis mapper for the stock table. */
@Mapper
public interface StockMapper {

    StockRow selectById(@Param("sku") String sku);

    int update(StockRow row);

    int insert(StockRow row);
}
