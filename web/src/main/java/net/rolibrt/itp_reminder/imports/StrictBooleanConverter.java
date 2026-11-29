package net.rolibrt.itp_reminder.imports;

import com.alibaba.excel.converters.Converter;
import com.alibaba.excel.enums.CellDataTypeEnum;
import com.alibaba.excel.metadata.GlobalConfiguration;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.metadata.data.WriteCellData;
import com.alibaba.excel.metadata.property.ExcelContentProperty;

/**
 * The Reminded column: an Excel TRUE/FALSE cell, or the text true/false in any case. The library's own
 * converter reads every other text ("yes", "da") as false, so a vehicle could get a second SMS; here
 * such a cell is an import problem.
 */
public class StrictBooleanConverter implements Converter<Boolean> {

    @Override
    public Class<?> supportJavaTypeKey() {
        return Boolean.class;
    }

    @Override
    public CellDataTypeEnum supportExcelTypeKey() {
        return CellDataTypeEnum.BOOLEAN;
    }

    @Override
    public Boolean convertToJavaData(ReadCellData<?> cell, ExcelContentProperty property, GlobalConfiguration configuration) {
        if (cell.getBooleanValue() != null) {
            return cell.getBooleanValue();
        }
        String text = VehicleSheetReader.cellText(cell);
        if (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false")) {
            return Boolean.valueOf(text);
        }
        throw new IllegalArgumentException("Not TRUE or FALSE: " + text);
    }

    @Override
    public WriteCellData<?> convertToExcelData(Boolean value, ExcelContentProperty property, GlobalConfiguration configuration) {
        return new WriteCellData<>(value);
    }
}
