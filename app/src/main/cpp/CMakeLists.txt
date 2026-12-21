cmake_minimum_required(VERSION 3.22)
project(presence CXX)

set(CMAKE_CXX_STANDARD 20)

find_package(discord_partner_sdk REQUIRED CONFIG)

add_library(presence SHARED presence.cpp)
target_link_libraries(presence discord_partner_sdk::discord_partner_sdk log)
