package com.nsapi.niceschoolapi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.nsapi.niceschoolapi.entity.Menu;
import com.nsapi.niceschoolapi.entity.ShowMenuVo;
import com.nsapi.niceschoolapi.common.cache.MenuVisibilityCache;
import com.nsapi.niceschoolapi.common.cache.UserAuthorizationCache;
import com.nsapi.niceschoolapi.mapper.MenuMapper;
import com.nsapi.niceschoolapi.service.MenuService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.Collections;


@Service
@Transactional(rollbackFor = Exception.class)
public class MenuServiceImpl extends ServiceImpl<MenuMapper,Menu> implements MenuService {

    @jakarta.annotation.Resource
    private MenuVisibilityCache visibilityCache;

    @jakarta.annotation.Resource
    private UserAuthorizationCache authorizationCache;

    @Override
    public List<ShowMenuVo> getShowMenuByUser(String id) {
        return visibilityCache.getOrLoad(id, () -> buildMenuTree(baseMapper.selectVisibleMenuRowsByUser(id)));
    }

    @Override
    public List<Menu> selectAllMenus(Map<String, Object> map) {
        return baseMapper.getMenus(map);
    }

    @Override
    public List<Menu> selectAllMenuList(Map<String, Object> map) {
        return baseMapper.selectByMap(map);
    }

    @Override
    public Menu selectById(String parentId) {
        return baseMapper.selectById(parentId);
    }

    @Override
    public Integer getCountByName(String name) {
        QueryWrapper<Menu> wrapper = new QueryWrapper<>();
        wrapper.eq("del_flag",false);
        wrapper.eq("name",name);
        return Math.toIntExact(baseMapper.selectCount(wrapper));
    }

    @Override
    public Integer getCountByPermission(String permission) {
        QueryWrapper<Menu> wrapper = new QueryWrapper<>();
        wrapper.eq("del_flag",false);
        wrapper.eq("permission",permission);
        return Math.toIntExact(baseMapper.selectCount(wrapper));
    }

    @Override
    public Integer selectFirstLevelMenuMaxSort() {
        QueryWrapper<Menu> wrapper = new QueryWrapper<>();
        Menu row = baseMapper.selectOne(wrapper.select("max(sort) as sort").isNull("parent_id"));
        return row == null || row.getSort() == null ? 1 : row.getSort() + 1;
    }

    @Override
    public Integer seleclMenuMaxSortByPArentId(String parentId) {
        QueryWrapper<Menu> wrapper = new QueryWrapper<>();
        Menu row = baseMapper.selectOne(wrapper.select("max(sort) as sort").eq("parent_id",parentId));
        return row == null || row.getSort() == null ? 1 : row.getSort() + 1;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdateMenu(Menu menu) {
        saveOrUpdate(menu);
        visibilityCache.clear();
        authorizationCache.clear();
    }

    private static List<ShowMenuVo> buildMenuTree(List<ShowMenuVo> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, ShowMenuVo> byId = new LinkedHashMap<>();
        for (ShowMenuVo row : rows) {
            row.setChildren(new ArrayList<>());
            byId.put(row.getId(), row);
        }
        List<ShowMenuVo> roots = new ArrayList<>();
        for (ShowMenuVo row : byId.values()) {
            String parentId = row.getPid();
            ShowMenuVo parent = parentId == null ? null : byId.get(parentId);
            if (parent == null) {
                roots.add(row);
            } else {
                parent.getChildren().add(row);
            }
        }
        return roots;
    }

}
