//
//  BottomNavigationView.swift
//  PrimeTalker
//
//  Created by Yaswanth reddy on 05/08/26.
//

import SwiftUI

enum BottomTab {
    case chats
    case translate
    case calls
    case settings
}

struct BottomNavigationView: View {

    @Binding var selectedTab: BottomTab

    var body: some View {

        HStack {

            navButton(
                image: "message",
                title: "Chats",
                tab: .chats
            )

            Spacer()

            navButton(
                image: "translate",
                title: "Translate",
                tab: .translate
            )

            Spacer()

            navButton(
                image: "phone",
                title: "Calls",
                tab: .calls
            )

            Spacer()

            navButton(
                image: "gearshape",
                title: "Settings",
                tab: .settings
            )

        }
        .padding(.horizontal,28)
        .padding(.vertical,12)
        .background(Color(red:34/255,
                          green:52/255,
                          blue:160/255))
    }

    @ViewBuilder
    func navButton(
        image: String,
        title: String,
        tab: BottomTab
    ) -> some View {

        Button {

            selectedTab = tab

        } label: {

            VStack(spacing:6) {

                Image(systemName: image)
                    .font(.system(size:22))

                Text(title)
                    .font(.system(size:15))

            }
            .foregroundColor(
                selectedTab == tab ? .white : .white.opacity(0.75)
            )
        }
    }
}
