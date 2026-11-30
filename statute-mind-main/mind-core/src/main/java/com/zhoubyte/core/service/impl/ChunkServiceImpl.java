package com.zhoubyte.core.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zhoubyte.core.model.entity.db.ChunkEntity;
import com.zhoubyte.core.repository.db.ChunkMapper;
import com.zhoubyte.core.service.ChunkService;
import org.springframework.stereotype.Service;

@Service
public class ChunkServiceImpl extends ServiceImpl<ChunkMapper, ChunkEntity> implements ChunkService {
}
