package com.sjhy.plugin.mcp.tools;

import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.AbstractMcpTool;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP 工具：重命名模板分组
 * <p>
 * 重命名分组（允许重命名 Default 组），若重命名的是当前分组则当前分组名跟随改变；
 * 不更新表配置中保存的旧 templateGroupName。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public class RenameTemplateGroupTool extends AbstractMcpTool {

    @Override
    public String getName() {
        return "rename_template_group";
    }

    @Override
    public String getDescription() {
        return "重命名指定模板分组。"
                + "新分组名必须非空、不同于原分组名且不与已有分组重名。";
    }

    @Override
    public Map<String, Object> getInputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", stringProp("原分组名（必填，可用 list_templates 查询）"));
        properties.put("newName", stringProp("新分组名（必填，非空非纯空白，不同于原分组名，不能与已有分组重名）"));
        return schema(properties, list("name", "newName"));
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("oldName", stringProp("原分组名"));
        properties.put("newName", stringProp("新分组名"));
        properties.put("currentGroup", stringProp("当前选中的模板分组名（原分组为当前分组时为新名）"));
        properties.put("groupCount", intProp("重命名后全部分组数量"));
        TemplateWriteSupport.putSavedProps(properties);
        return schema(properties, list("oldName", "newName", "currentGroup", "groupCount", "saved"));
    }

    @Override
    public Object call(Map<String, Object> args) {
        String name = TemplateWriteSupport.requireNonBlankArg(args, "name");
        String newName = TemplateWriteSupport.requireNonBlankArg(args, "newName");
        return TemplateWriteSupport.write(() -> renameGroup(name, newName));
    }

    /**
     * 重命名分组（EDT 上执行）
     *
     * @param name    原分组名
     * @param newName 新分组名
     * @return 结果
     */
    private Map<String, Object> renameGroup(String name, String newName) {
        SettingsStorageDTO storage = TemplateWriteSupport.storage();
        TemplateWriteSupport.requireGroup(storage, name);
        if (newName.equals(name)) {
            throw new IllegalArgumentException("新分组名与原分组名相同: " + name);
        }
        Map<String, TemplateGroup> oldMap = TemplateWriteSupport.copyGroupMap(storage);
        if (oldMap.containsKey(newName)) {
            throw new IllegalArgumentException("模板分组已存在: " + newName
                    + "，可用分组: " + TemplateWriteSupport.groupNames(storage) + "（可用 list_templates 查询）");
        }
        // 重建 map 保持分组顺序，并深拷贝分组避免改动读方持有的旧分组对象
        Map<String, TemplateGroup> newMap = new LinkedHashMap<>();
        for (Map.Entry<String, TemplateGroup> entry : oldMap.entrySet()) {
            if (name.equals(entry.getKey())) {
                TemplateGroup renamed = entry.getValue() == null ? new TemplateGroup() : entry.getValue().cloneObj();
                renamed.setName(newName);
                newMap.put(newName, renamed);
            } else {
                newMap.put(entry.getKey(), entry.getValue());
            }
        }
        storage.setTemplateGroupMap(newMap);
        if (name.equals(storage.getCurrTemplateGroupName())) {
            storage.setCurrTemplateGroupName(newName);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("oldName", name);
        result.put("newName", newName);
        result.put("currentGroup", storage.getCurrTemplateGroupName());
        result.put("groupCount", newMap.size());
        return result;
    }
}
