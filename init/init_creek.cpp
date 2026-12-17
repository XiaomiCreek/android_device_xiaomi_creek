/*
 * Copyright (C) 2023 Paranoid Android
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

#include <sys/sysinfo.h>
#include <unistd.h>
#include <vector>

#include <android-base/properties.h>
#define _REALLY_INCLUDE_SYS__SYSTEM_PROPERTIES_H_
#include <sys/_system_properties.h>

#include "property_service.h"
#include "vendor_init.h"

using android::base::GetProperty;

namespace {

const std::vector<std::string> ro_props_default_source_order = {
    "",
    "odm.",
    "product.",
    "system.",
    "system_ext.",
    "vendor.",
};

void property_override(const std::string& prop, const std::string& value, bool add = true) {
    auto pi = (prop_info*) __system_property_find(prop.c_str());
    if (pi != nullptr) {
        __system_property_update(pi, value.c_str(), value.size());
    } else if (add) {
        __system_property_add(prop.c_str(), prop.size(), value.c_str(), value.size());
    }
}

void set_ro_build_prop(const std::string& prop, const std::string& value) {
    for (const auto& source : ro_props_default_source_order) {
        property_override("ro.product." + source + prop, value, source.empty());
    }
}

void load_device_props(const std::string& brand, const std::string& marketname,
                       const std::string& model, const std::string& name) {
    set_ro_build_prop("brand", brand);
    set_ro_build_prop("device", "creek");
    set_ro_build_prop("manufacturer", "Xiaomi");
    set_ro_build_prop("model", model);
    set_ro_build_prop("name", name);
    property_override("ro.product.marketname", marketname);
    property_override("ro.product.odm.marketname", marketname);
    property_override("ro.product.mod_device", name);
    property_override("bluetooth.device.default_name", marketname);
    property_override("vendor.usb.product_string", marketname);
}

}  // namespace

void vendor_load_properties() {
    std::string sku = GetProperty("ro.boot.product.hardware.sku", "");

    // If bootloader didn't supply an SKU, set a safe default for ODM import
    if (sku.empty()) {
        sku = "o19a";
        property_override("ro.boot.product.hardware.sku", sku);
    }

    if (access("/system/bin/recovery", F_OK) != 0) {
        if (sku == "o19ap") {
            load_device_props("POCO", "POCO M7", "25062PC34G", "creek_p_global");
        } else if (sku == "o19aperp") {
            load_device_props("POCO", "POCO M7", "25062PC34E", "creek_p_eea");
        } else if (sku == "o19ae") {
            load_device_props("Redmi", "Redmi 15", "25062RN2DY", "creek_n_global");
        } else if (sku == "o19aeerp") {
            load_device_props("Redmi", "Redmi 15", "25062RN2DE", "creek_n_eea");
        } else if (sku == "o19al") {
            load_device_props("Redmi", "Redmi 15", "25062RN2DL", "creek_global");
        } else {
            load_device_props("Redmi", "Redmi 15", "25062RN2DA", "creek_global");
        }

        // Override first api level for Play Integrity if needed
        property_override("ro.product.first_api_level", "33");
    }

    // Set hardware revision
    property_override("ro.boot.hardware.revision", GetProperty("ro.boot.hwversion", ""));

    // Dalvik heap calculation based on RAM size
    std::string heapstartsize, heapgrowthlimit, heapsize, heapminfree,
            heapmaxfree, heaptargetutilization;

    struct sysinfo sys;
    sysinfo(&sys);

    if (sys.totalram > 5072ull * 1024 * 1024) {
        // from - phone-xhdpi-6144-dalvik-heap.mk
        heapstartsize = "16m";
        heapgrowthlimit = "256m";
        heapsize = "512m";
        heaptargetutilization = "0.5";
        heapminfree = "8m";
        heapmaxfree = "32m";
    } else if (sys.totalram > 3072ull * 1024 * 1024) {
        // from - phone-xhdpi-4096-dalvik-heap.mk
        heapstartsize = "8m";
        heapgrowthlimit = "192m";
        heapsize = "512m";
        heaptargetutilization = "0.6";
        heapminfree = "8m";
        heapmaxfree = "16m";
    } else {
        // from - phone-xhdpi-2048-dalvik-heap.mk
        heapstartsize = "8m";
        heapgrowthlimit = "192m";
        heapsize = "512m";
        heaptargetutilization = "0.75";
        heapminfree = "512k";
        heapmaxfree = "8m";
    }

    property_override("dalvik.vm.heapstartsize", heapstartsize);
    property_override("dalvik.vm.heapgrowthlimit", heapgrowthlimit);
    property_override("dalvik.vm.heapsize", heapsize);
    property_override("dalvik.vm.heaptargetutilization", heaptargetutilization);
    property_override("dalvik.vm.heapminfree", heapminfree);
    property_override("dalvik.vm.heapmaxfree", heapmaxfree);
}
