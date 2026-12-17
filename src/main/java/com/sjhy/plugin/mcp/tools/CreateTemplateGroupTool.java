package com.sjhy.plugin.mcp.tools;

import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.AbstractMcpTool;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP 工具：新建模板分组
 * <p>
 * 创建一个空的模板分组（不切换当前分组），新建后可用 create_template 添加模板。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public class CreateTemplateGroupTool extends AbstractMcpTool {

    @Override
    public String getName() {
        return "create_template_group";
    }

    @Override
    public String getDescription() {
        return "新建一个空的模板分组。"
                + "分组名不能与已有分组重名。";
    }

    @Override
    public Map<String, Object> getInputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", stringProp("新分组名（必填，非空非纯空白，不能与已有分组重名）"));
        return schema(properties, list("name"));
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("name", stringProp("新建的分组名"));
        properties.put("groupCount", intProp("创建后全部分组数量"));
        properties.put("currentGroup", stringProp("当前选中的模板分组名"));
        properties.put("groups", stringArrayProp("创建后全部模板分组名"));
        TemplateWriteSupport.putSavedProps(properties);
        return schema(properties, list("name", "groupCount", "currentGroup", "groups", "saved"));
    }

    @Override
    public Object call(Map<String, Object> args) {
        String name = TemplateWriteSupport.requireNonBlankArg(args, "name");
        return TemplateWriteSupport.write(() -> createGroup(name));
    }

    /**
     * 新建空分组（EDT 上执行）
     *
     * @param name 分组名
     * @return 结果
     */
    private Map<String, Object> createGroup(String name) {
        SettingsStorageDTO storage = TemplateWriteSupport.storage();
        Map<String, TemplateGroup> newMap = TemplateWriteSupport.copyGroupMap(storage);
        if (newMap.containsKey(name)) {
            throw new IllegalArgumentException("模板分组已存在: " + name
                    + "，可用分组: " + TemplateWriteSupport.groupNames(storage) + "（可用 list_templates 查询）");
        }
        TemplateGroup group = new TemplateGroup();
        group.setName(name);
        group.setElementList(new ArrayList<>());
        newMap.put(name, group);
        storage.setTemplateGroupMap(newMap);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", name);
        result.put("groupCount", newMap.size());
        result.put("currentGroup", storage.getCurrTemplateGroupName());
        result.put("groups", TemplateWriteSupport.groupNames(storage));
        return result;
    }
}
