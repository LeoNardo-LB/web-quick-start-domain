package ${package}.infrastructure.order;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** MyBatis mapper for the order table; SQL lives in mapper/OrderMapper.xml. */
@Mapper
public interface OrderMapper {

    OrderRow selectById(@Param("id") String id);

    int update(OrderRow row);

    int insert(OrderRow row);
}
