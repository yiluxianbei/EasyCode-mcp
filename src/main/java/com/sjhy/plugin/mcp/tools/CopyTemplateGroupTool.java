package com.sjhy.plugin.mcp.tools;

import com.sjhy.plugin.dto.SettingsStorageDTO;
import com.sjhy.plugin.entity.TemplateGroup;
import com.sjhy.plugin.mcp.AbstractMcpTool;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MCP 工具：复制模板分组
 * <p>
 * 深拷贝源分组及组内全部模板到新分组（与 UI 的复制分组一致），不切换当前分组。
 *
 * @author makejava
 * @version 1.0.0
 * @since 2024/01/01
 */
public class CopyTemplateGroupTool extends AbstractMcpTool {

    @Override
    public String getName() {
        return "copy_template_group";
    }

    @Override
    public String getDescription() {
        return "复制指定模板分组及组内全部模板到新分组名。"
                + "源分组必须存在，新分组名不能与已有分组重名。";
    }

    @Override
    public Map<String, Object> getInputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("sourceGroup", stringProp("源模板分组名（必填，可用 list_templates 查询）"));
        properties.put("newGroup", stringProp("新分组名（必填，非空非纯空白，不能与已有分组重名）"));
        return schema(properties, list("sourceGroup", "newGroup"));
    }

    @Override
    public Map<String, Object> getOutputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("sourceGroup", stringProp("源模板分组名"));
        properties.put("name", stringProp("新分组名"));
        properties.put("templateCount", intProp("新分组内模板数量"));
        properties.put("templates", stringArrayProp("新分组内模板名列表"));
        properties.put("groupCount", intProp("复制后全部分组数量"));
        properties.put("currentGroup", stringProp("当前选中的模板分组名"));
        TemplateWriteSupport.putSavedProps(properties);
        return schema(properties, list("sourceGroup", "name", "templateCount", "templates", "groupCount", "currentGroup", "saved"));
    }

    @Override
    public Object call(Map<String, Object> args) {
        String sourceGroup = TemplateWriteSupport.requireNonBlankArg(args, "sourceGroup");
        String newGroup = TemplateWriteSupport.requireNonBlankArg(args, "newGroup");
        return TemplateWriteSupport.write(() -> copyGroup(sourceGroup, newGroup));
    }

    /**
     * 复制分组（EDT 上执行）
     *
     * @param sourceGroup 源分组名
     * @param newGroup    新分组名
     * @return 结果
     */
    private Map<String, Object> copyGroup(String sourceGroup, String newGroup) {
        SettingsStorageDTO storage = TemplateWriteSupport.storage();
        TemplateGroup source = TemplateWriteSupport.requireGroup(storage, sourceGroup);
        Map<String, TemplateGroup> newMap = TemplateWriteSupport.copyGroupMap(storage);
        if (newMap.containsKey(newGroup)) {
            throw new IllegalArgumentException("模板分组已存在: " + newGroup
                    + "，可用分组: " + TemplateWriteSupport.groupNames(storage) + "（可用 list_templates 查询）");
        }
        TemplateGroup copy = source.cloneObj();
        copy.setName(newGroup);
        newMap.put(newGroup, copy);
        storage.setTemplateGroupMap(newMap);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceGroup", sourceGroup);
        result.put("name", newGroup);
        result.put("templateCount", TemplateWriteSupport.templateNames(copy).size());
        result.put("templates", TemplateWriteSupport.templateNames(copy));
        result.put("groupCount", newMap.size());
        result.put("currentGroup", storage.getCurrTemplateGroupName());
        return result;
    }
}
