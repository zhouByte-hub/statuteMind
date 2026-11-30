package com.zhoubyte.core.repository.db;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhoubyte.core.model.entity.db.ChunkEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ChunkMapper extends BaseMapper<ChunkEntity> {
}
