package com.zhoubyte.core.repository.db;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhoubyte.core.model.entity.db.ImportTaskEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ImportTaskMapper extends BaseMapper<ImportTaskEntity> {
}
