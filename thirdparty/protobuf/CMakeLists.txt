set(protobuf_BUILD_TESTS OFF CACHE BOOL "Disable testing in protobuf" FORCE)
set(protobuf_WITH_ZLIB ON CACHE BOOL "Disable zlib support in protobuf" FORCE)

set(_SAVED_CMAKE_ARCHIVE_OUTPUT_DIRECTORY ${CMAKE_ARCHIVE_OUTPUT_DIRECTORY})
set(CMAKE_ARCHIVE_OUTPUT_DIRECTORY ${EXTERNAL_LIB_DIR})
add_subdirectory(protobuf-3.21.12/cmake protobuf-3.21.12)
set(CMAKE_ARCHIVE_OUTPUT_DIRECTORY ${_SAVED_CMAKE_ARCHIVE_OUTPUT_DIRECTORY})
unset(_SAVED_CMAKE_ARCHIVE_OUTPUT_DIRECTORY)

if(CMAKE_CXX_COMPILER_ID MATCHES "Clang")
    target_compile_options(libprotobuf PRIVATE 
        -Wno-deprecated-declarations 
        -Wno-invalid-noreturn 
        -Wno-unused-function
    )
    # 交叉编译时 libprotoc 和 protoc 可能不会被构建
    if(TARGET libprotoc)
        target_compile_options(libprotoc PRIVATE 
            -Wno-unused-private-field 
            -Wno-unused-function
        )
    endif()
    if(TARGET protoc)
        target_compile_options(protoc PRIVATE 
            -Wno-unused-private-field 
            -Wno-unused-function
        )
    endif()
elseif(CMAKE_CXX_COMPILER_ID STREQUAL "GNU")
    target_compile_options(libprotobuf PRIVATE 
        -Wno-deprecated-declarations 
        -Wno-unused-function
        -Wno-maybe-uninitialized
        -Wno-sign-compare
        -Wno-return-type
        -Wno-stringop-overflow
    )
    # 交叉编译时 libprotoc 和 protoc 可能不会被构建
    if(TARGET libprotoc)
        target_compile_options(libprotoc PRIVATE 
            -Wno-unused-private-field 
            -Wno-unused-function
            -Wno-unused-but-set-variable
            -Wno-sign-compare
        )
    endif()
    if(TARGET protoc)
        target_compile_options(protoc PRIVATE 
            -Wno-unused-private-field 
            -Wno-unused-function
            -Wno-unused-but-set-variable
            -Wno-sign-compare
        )
    endif()
endif()

get_target_property(libprotobuf_SOURCE_DIR libprotobuf SOURCE_DIR)
get_filename_component(libprotobuf_INCLUDE_DIR ${libprotobuf_SOURCE_DIR}/../src ABSOLUTE)

set(PROTOBUF_FOUND TRUE PARENT_SCOPE)
set(PROTOBUF_INCLUDE_DIR ${libprotobuf_INCLUDE_DIR} PARENT_SCOPE)
set(PROTOBUF_INCLUDE_DIRS ${libprotobuf_INCLUDE_DIR} PARENT_SCOPE)

set(PROTOBUF_LIBRARY $<TARGET_FILE:libprotobuf> PARENT_SCOPE)
set(PROTOBUF_LIBRARIES $<TARGET_FILE:libprotobuf> PARENT_SCOPE)

set(PROTOBUF_LITE_LIBRARY $<TARGET_FILE:libprotobuf-lite> PARENT_SCOPE)
set(PROTOBUF_LITE_LIBRARIES $<TARGET_FILE:libprotobuf-lite> PARENT_SCOPE)

set(PROTOBUF_PROTOC_LIBRARY $<TARGET_FILE:libprotoc> PARENT_SCOPE)
set(PROTOBUF_PROTOC_LIBRARIES $<TARGET_FILE:libprotoc> PARENT_SCOPE)
set(PROTOBUF_PROTOC_EXECUTABLE $<TARGET_FILE:protoc> PARENT_SCOPE)

# 为交叉编译提供备选的 protoc 路径设置
if(TARGET protoc)
    set(PROTOBUF_PROTOC_EXECUTABLE $<TARGET_FILE:protoc> PARENT_SCOPE)
else()
    # 使用预设的 host protoc (通过 CC_PROTOBUF_PROTOC_ 变量)
    if(DEFINED CC_PROTOBUF_PROTOC_)
        set(PROTOBUF_PROTOC_EXECUTABLE ${CC_PROTOBUF_PROTOC_} PARENT_SCOPE)
    endif()
endif()

if(TARGET libprotoc)
    set(PROTOBUF_PROTOC_LIBRARY $<TARGET_FILE:libprotoc> PARENT_SCOPE)
    set(PROTOBUF_PROTOC_LIBRARIES $<TARGET_FILE:libprotoc> PARENT_SCOPE)
endif()
