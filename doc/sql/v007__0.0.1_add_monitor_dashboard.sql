INSERT INTO `sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`, `query`, `route_name`, `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`, `icon`, `create_by`, `create_time`, `update_by`, `update_time`, `remark`)
VALUES
  (2060, '实时监控看板', 2, 7, 'dashboard', 'monitor/dashboard/index', '', '', 1, 0, 'C', '0', '0', 'monitor:dashboard:list', 'dashboard', 'admin', NOW(), '', NULL, '实时监控看板菜单');

INSERT INTO `sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`, `query`, `route_name`, `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`, `icon`, `create_by`, `create_time`, `update_by`, `update_time`, `remark`)
VALUES
  (2061, '实时监控看板查询', 2060, 1, '#', '', '', '', 1, 0, 'F', '0', '0', 'monitor:dashboard:query', '#', 'admin', NOW(), '', NULL, '');

INSERT INTO `sys_role_menu` (`role_id`, `menu_id`)
VALUES
  (1, 2060),
  (1, 2061);
