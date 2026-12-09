package com.zhoubyte.core.repository.db;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhoubyte.core.model.entity.db.ImportTaskEntity;
import com.zhoubyte.core.model.request.ImportTaskQuery;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ImportTaskMapper extends BaseMapper<ImportTaskEntity> {

}
