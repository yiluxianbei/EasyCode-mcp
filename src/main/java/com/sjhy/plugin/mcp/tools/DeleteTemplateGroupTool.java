package com.sjhy.plugin.mcp.tools;

import com.sjhy.plugin.dict.GlobalDict;
import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.AbstractMcpTool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP 工具：删除模板分组
 * <p>
 * 删除指定模板分组（允许删除 Default 组）。若删除的是当前分组则切换到剩余第一个分组；
 * 若删除后全部分组为空，则用默认配置重建 Default 组并设为当前分组。
 * 不更新表配置中保存的旧 templateGroupName。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public class DeleteTemplateGroupTool extends AbstractMcpTool {

    @Override
    public String getName() {
        return "delete_template_group";
    }

    @Override
    public String getDescription() {
        return "删除指定模板分组及其全部模板。"
                + "若删除的是当前分组，当前分组切换到剩余第一个分组。";
    }

    @Override
    public Map<String, Object> getInputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", stringProp("要删除的模板分组名（必填，可用 list_templates 查询）"));
        return schema(properties, list("name"));
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", stringProp("被删除的分组名"));
        properties.put("currentGroup", stringProp("删除后的当前模板分组名"));
        properties.put("groupCount", intProp("删除后剩余分组数量"));
        properties.put("remainingGroups", stringArrayProp("删除后剩余的全部分组名"));
        properties.put("defaultRecreated", booleanProp("是否因删空全部分组而用默认配置重建了 Default 组"));
        TemplateWriteSupport.putSavedProps(properties);
        return schema(properties, list("name", "currentGroup", "groupCount", "remainingGroups", "defaultRecreated", "saved"));
    }

    @Override
    public Object call(Map<String, Object> args) {
        String name = TemplateWriteSupport.requireNonBlankArg(args, "name");
        return TemplateWriteSupport.write(() -> deleteGroup(name));
    }

    /**
     * 删除分组（EDT 上执行）
     *
     * @param name 分组名
     * @return 结果
     */
    private Map<String, Object> deleteGroup(String name) {
        SettingsStorageDTO storage = TemplateWriteSupport.storage();
        TemplateWriteSupport.requireGroup(storage, name);
        Map<String, TemplateGroup> newMap = TemplateWriteSupport.copyGroupMap(storage);
        newMap.remove(name);

        boolean defaultRecreated = false;
        if (newMap.isEmpty()) {
            TemplateGroup defaultTemplateGroup = SettingsStorageDTO.defaultVal()
                    .getTemplateGroupMap().get(GlobalDict.DEFAULT_GROUP_NAME);
            TemplateGroup rebuilt = defaultTemplateGroup == null
                    ? new TemplateGroup() : defaultTemplateGroup.cloneObj();
            rebuilt.setName(GlobalDict.DEFAULT_GROUP_NAME);
            if (rebuilt.getElementList() == null) {
                rebuilt.setElementList(new ArrayList<>());
            }
            newMap.put(GlobalDict.DEFAULT_GROUP_NAME, rebuilt);
            defaultRecreated = true;
        }

        String currentGroup = storage.getCurrTemplateGroupName();
        if (currentGroup == null || currentGroup.equals(name) || !newMap.containsKey(currentGroup)) {
            currentGroup = newMap.keySet().iterator().next();
        }
        storage.setTemplateGroupMap(newMap);
        storage.setCurrTemplateGroupName(currentGroup);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", name);
        result.put("currentGroup", currentGroup);
        result.put("groupCount", newMap.size());
        result.put("remainingGroups", new ArrayList<>(newMap.keySet()));
        result.put("defaultRecreated", defaultRecreated);
        return result;
    }
}
